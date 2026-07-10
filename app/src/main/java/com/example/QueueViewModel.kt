package com.example

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QueueViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val repository = SupabaseRepository(application)
    private var webServer: WebServer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    // UI Navigation State
    private val _currentScreen = MutableStateFlow(Screen.Register)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    // Real-time tickets list
    private val _tickets = MutableStateFlow<List<Ticket>>(emptyList())
    val tickets: StateFlow<List<Ticket>> = _tickets.asStateFlow()

    // Real-time operators list
    private val _operators = MutableStateFlow<List<Operador>>(emptyList())
    val operators: StateFlow<List<Operador>> = _operators.asStateFlow()

    // Supabase configs
    val supabaseUrl = repository.supabaseUrl
    val supabaseKey = repository.supabaseKey
    val isSupabaseConfigured = repository.isConfigured
    val connectionStatus = repository.connectionStatus
    val lastError = repository.lastError

    fun clearLastError() {
        repository.clearError()
    }

    // WebServer States
    private val _webServerIp = MutableStateFlow<String?>("0.0.0.0")
    val webServerIp: StateFlow<String?> = _webServerIp.asStateFlow()

    private val _isWebServerRunning = MutableStateFlow(false)
    val isWebServerRunning: StateFlow<Boolean> = _isWebServerRunning.asStateFlow()

    // UI Loading state
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Track last called ticket to avoid repeating TTS on the device during background syncs
    private var lastSpokenTicketId: String? = null

    // Job for background polling
    private var pollingJob: Job? = null

    init {
        // Initialize TTS
        try {
            tts = TextToSpeech(application, this)
        } catch (e: Exception) {
            Log.e("QueueViewModel", "Failed to initialize TTS: ${e.message}")
        }

        // Initialize WebServer with full REST API action handlers
        webServer = WebServer(
            context = application,
            ticketProvider = { _tickets.value },
            operatorProvider = { _operators.value },
            configProvider = {
                mapOf(
                    "url" to supabaseUrl.value,
                    "key" to supabaseKey.value,
                    "isConfigured" to isSupabaseConfigured.value,
                    "connectionStatus" to connectionStatus.value,
                    "lastError" to lastError.value,
                    "serverIp" to (webServerIp.value ?: "0.0.0.0")
                )
            },
            onRegisterTicket = { nome, customId, operador ->
                registerNewTicket(nome, customId, operador)
            },
            onCallNext = { destino ->
                callNextTicket(destino)
            },
            onUpdateTicket = { idSenha, status, destino ->
                updateTicketStatus(idSenha, status, destino)
            },
            onRecallTicket = { ticketId, destino ->
                val ticket = _tickets.value.find { it.id_senha == ticketId }
                if (ticket != null) {
                    recallTicket(ticket, destino)
                }
            },
            onClearQueue = {
                clearAllQueue()
            },
            onRegisterOperator = { atendedor, foto, status ->
                registerNewOperator(atendedor, foto, status)
            },
            onUpdateOperator = { id, atendedor, foto, status ->
                updateOperator(id, atendedor, foto, status)
            },
            onDeleteOperator = { id ->
                deleteOperator(id)
            },
            onSaveConfig = { url, key ->
                saveSupabaseConfig(url, key)
            },
            onClearConfig = {
                clearSupabaseConfig()
            }
        )
        
        // Start web server on port 8080 automatically
        startWebServer()

        // Start real-time sync polling
        startSyncPolling()
    }

    enum class Screen {
        Register,      // Screen to add/generate ticket
        MobileStation, // Screen for clerk to call next tickets
        TvPanel,       // Dashboard TV layout inside the app
        Settings,      // Supabase configuration
        Operators      // Manage operator CRUD
    }

    fun setScreen(screen: Screen) {
        _currentScreen.value = screen
    }

    // TTS initialization callback
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("pt", "BR"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("QueueViewModel", "Language pt-BR is not supported")
            } else {
                isTtsReady = true
            }
        } else {
            Log.e("QueueViewModel", "TTS Initialization failed")
        }
    }

    // Start background sync
    fun startSyncPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                try {
                    val remoteTickets = repository.getTickets()
                    _tickets.value = remoteTickets

                    val remoteOperators = repository.getOperators()
                    _operators.value = remoteOperators

                    // Check if there is an active called ticket ("Chamado") that we need to announce locally
                    val callingTickets = remoteTickets.filter { it.status == "Chamado" }
                    if (callingTickets.isNotEmpty()) {
                        // Find the newest or latest calling ticket
                        val latestCalling = callingTickets.maxByOrNull { t -> t.id_senha }
                        if (latestCalling != null && latestCalling.id_senha != lastSpokenTicketId) {
                            lastSpokenTicketId = latestCalling.id_senha
                            // Only announce out loud if we are on the TV Panel screen (to avoid annoying the register clerk)
                            // Or we can announce globally if desired. Let's do it if we are in TV panel or globally.
                            announceTicketLocally(latestCalling)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("QueueViewModel", "Sync polling error: ${e.message}")
                }
                delay(2000) // Poll every 2 seconds for active sync
            }
        }
    }

    fun forceSync() {
        viewModelScope.launch {
            _isLoading.value = true
            val list = repository.getTickets()
            _tickets.value = list
            val ops = repository.getOperators()
            _operators.value = ops
            _isLoading.value = false
        }
    }

    // Speak and Play Beep locally
    private fun announceTicketLocally(ticket: Ticket) {
        viewModelScope.launch(Dispatchers.Main) {
            // Play Beep Tone
            try {
                val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
                toneGen.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
                delay(200)
                toneGen.startTone(ToneGenerator.TONE_CDMA_PIP, 250)
                toneGen.release()
            } catch (e: Exception) {
                Log.e("QueueViewModel", "Error playing local beep: ${e.message}")
            }

            // Speak out loud
            if (isTtsReady && tts != null) {
                val digitsSpaced = ticket.id_senha.map { it.toString() }.joinToString(" ")
                val message = "Senha $digitsSpaced, ${ticket.nome}, por favor dirija-se ao ${ticket.destino ?: "atendimento"}"
                tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "senha_call")
            }
        }
    }

    // Save Supabase Configuration
    fun saveSupabaseConfig(url: String, key: String) {
        repository.saveConfig(url, key)
        forceSync()
    }

    fun clearSupabaseConfig() {
        repository.clearConfig()
        forceSync()
    }

    // Web Server management
    fun startWebServer() {
        webServer?.start()
        _webServerIp.value = webServer?.serverIp?.value
        _isWebServerRunning.value = webServer?.isRunning?.value ?: false
    }

    fun stopWebServer() {
        webServer?.stop()
        _isWebServerRunning.value = false
        _webServerIp.value = "0.0.0.0"
    }

    // Create a new password ticket
    fun registerNewTicket(nome: String, customId: String = "", operador: String? = null): Boolean {
        if (nome.trim().isEmpty()) return false

        val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val currentTime = timeFormatter.format(Date())

        // Calculate next ID
        val nextId = if (customId.trim().isNotEmpty()) {
            customId.trim().uppercase(Locale.getDefault())
        } else {
            generateNextId()
        }

        val newTicket = Ticket(
            id_senha = nextId,
            nome = nome.trim(),
            horario_entrada = currentTime,
            status = "Aguardando",
            destino = null,
            operador = operador
        )

        viewModelScope.launch {
            _isLoading.value = true
            val success = repository.insertTicket(newTicket)
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
        return true
    }

    private fun generateNextId(): String {
        val todayTickets = _tickets.value
        // Match numbers like A-001 or just 1, 2, 3
        // Let's filter tickets that start with a prefix or are numbers
        val numbers = todayTickets.mapNotNull { ticket ->
            val code = ticket.id_senha
            if (code.startsWith("S-")) {
                code.substring(2).toIntOrNull()
            } else {
                code.toIntOrNull()
            }
        }
        val nextNum = (numbers.maxOrNull() ?: 0) + 1
        return "S-%03d".format(nextNum)
    }

    // Call Next ticket from Mobile Station
    fun callNextTicket(destino: String) {
        viewModelScope.launch {
            _isLoading.value = true
            
            // Find oldest ticket with "Aguardando" status
            val waiting = _tickets.value
                .filter { it.status == "Aguardando" }
                .minByOrNull { it.id_senha } // Get oldest

            if (waiting != null) {
                // Update its status to "Chamado" and assign the selected destino desk
                val success = repository.updateTicket(waiting.id_senha, "Chamado", destino)
                if (success) {
                    forceSync()
                }
            }
            _isLoading.value = false
        }
    }

    // Select a ticket to change its status manually
    fun updateTicketStatus(idSenha: String, newStatus: String, destino: String? = null) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = repository.updateTicket(idSenha, newStatus, destino)
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
    }

    // Trigger explicit call (repeating the sound announcement)
    fun recallTicket(ticket: Ticket, destino: String) {
        viewModelScope.launch {
            _isLoading.value = true
            // Setting it to called again will trigger sync refresh and local announcement
            val success = repository.updateTicket(ticket.id_senha, "Chamado", destino)
            if (success) {
                lastSpokenTicketId = null // Reset so it announces again
                forceSync()
            }
            _isLoading.value = false
        }
    }

    // Reset/Clear all tickets
    fun clearAllQueue() {
        viewModelScope.launch {
            _isLoading.value = true
            repository.clearAllTickets()
            forceSync()
            _isLoading.value = false
        }
    }

    // Operator CRUD methods
    fun registerNewOperator(atendedor: String, foto: String, status: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val nextId = (repository.getOperators().map { it.id.toIntOrNull() ?: 0 }.maxOrNull() ?: 0) + 1
            val op = Operador(id = nextId.toString(), atendedor = atendedor, foto = foto, status = status)
            val success = repository.insertOperator(op)
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
    }

    fun updateOperator(id: String, atendedor: String, foto: String, status: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = repository.updateOperator(id, atendedor, foto, status)
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
    }

    fun deleteOperator(id: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val success = repository.deleteOperator(id)
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
    }

    fun clearAllOperators() {
        viewModelScope.launch {
            _isLoading.value = true
            val success = repository.clearAllOperators()
            if (success) {
                forceSync()
            }
            _isLoading.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        webServer?.stop()
        tts?.stop()
        tts?.shutdown()
        pollingJob?.cancel()
    }
}
