package com.example

import android.content.Context
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class SupabaseRepository(private val context: Context) {

    private val sharedPrefs = context.getSharedPreferences("supabase_config", Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val ticketListAdapter = moshi.adapter<List<Ticket>>(Types.newParameterizedType(List::class.java, Ticket::class.java))
    private val ticketAdapter = moshi.adapter(Ticket::class.java)
    private val operadorListAdapter = moshi.adapter<List<Operador>>(Types.newParameterizedType(List::class.java, Operador::class.java))
    private val operadorAdapter = moshi.adapter(Operador::class.java)

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    // Configuration states
    private val _supabaseUrl = MutableStateFlow("")
    val supabaseUrl: StateFlow<String> = _supabaseUrl.asStateFlow()

    private val _supabaseKey = MutableStateFlow("")
    val supabaseKey: StateFlow<String> = _supabaseKey.asStateFlow()

    private val _isConfigured = MutableStateFlow(false)
    val isConfigured: StateFlow<Boolean> = _isConfigured.asStateFlow()

    private val _connectionStatus = MutableStateFlow("Local / Desconectado")
    val connectionStatus: StateFlow<String> = _connectionStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearError() {
        _lastError.value = null
    }

    // In-memory local tickets as fallback or cache
    private val _localTickets = MutableStateFlow<List<Ticket>>(emptyList())
    val localTickets: StateFlow<List<Ticket>> = _localTickets.asStateFlow()

    // In-memory local operators as fallback or cache
    private val _localOperators = MutableStateFlow<List<Operador>>(emptyList())
    val localOperators: StateFlow<List<Operador>> = _localOperators.asStateFlow()

    init {
        loadConfig()
    }

    private fun loadConfig() {
        // Try to get from Shared Preferences first
        var url = sharedPrefs.getString("url", "") ?: ""
        var key = sharedPrefs.getString("key", "") ?: ""

        // If not in SharedPreferences, try to get from BuildConfig if they aren't the template placeholders
        if (url.isEmpty() || url.contains("your-project")) {
            try {
                val buildConfigUrl = BuildConfig::class.java.getField("SUPABASE_URL").get(null) as? String ?: ""
                if (buildConfigUrl.isNotEmpty() && !buildConfigUrl.contains("your-project")) {
                    url = buildConfigUrl
                }
            } catch (e: Exception) {
                Log.d("Supabase", "BuildConfig.SUPABASE_URL not found or placeholder: ${e.message}")
            }
        }

        if (key.isEmpty() || key.contains("your-supabase-anon-key")) {
            try {
                val buildConfigKey = BuildConfig::class.java.getField("SUPABASE_KEY").get(null) as? String ?: ""
                if (buildConfigKey.isNotEmpty() && !buildConfigKey.contains("your-supabase-anon-key")) {
                    key = buildConfigKey
                }
            } catch (e: Exception) {
                Log.d("Supabase", "BuildConfig.SUPABASE_KEY not found or placeholder: ${e.message}")
            }
        }

        _supabaseUrl.value = url
        _supabaseKey.value = key

        val valid = url.isNotEmpty() && key.isNotEmpty() && url.startsWith("http")
        _isConfigured.value = valid
        _connectionStatus.value = if (valid) "Conectado ao Supabase" else "Modo Local (Configuração pendente)"
        
        // Load initial local mock data if empty
        loadInitialMockData()
    }

    fun saveConfig(url: String, key: String) {
        sharedPrefs.edit()
            .putString("url", url.trim())
            .putString("key", key.trim())
            .apply()
        loadConfig()
    }

    fun clearConfig() {
        sharedPrefs.edit().clear().apply()
        loadConfig()
    }

    private fun loadInitialMockData() {
        if (_localTickets.value.isEmpty()) {
            _localTickets.value = listOf(
                Ticket("A-001", "Maria Silva", "18:10:00", "Atendido", "Guichê 1"),
                Ticket("A-002", "João Souza", "18:15:00", "Aguardando", null),
                Ticket("A-003", "Ana Costa", "18:20:00", "Aguardando", null)
            )
        }
        if (_localOperators.value.isEmpty()) {
            _localOperators.value = listOf(
                Operador("1", "Carlos Oliveira", "avatar_1", "Ativo"),
                Operador("2", "Beatriz Santos", "avatar_2", "Ativo"),
                Operador("3", "Fernanda Lima", "avatar_3", "Inativo")
            )
        }
    }

    // HTTP Helper for Supabase requests
    private fun buildRequest(path: String, method: String, jsonBody: String? = null): Request {
        val url = "${_supabaseUrl.value.removeSuffix("/")}$path"
        val builder = Request.Builder()
            .url(url)
            .addHeader("apikey", _supabaseKey.value)
            .addHeader("Authorization", "Bearer ${_supabaseKey.value}")
            .addHeader("Content-Type", "application/json")

        if (jsonBody != null) {
            val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
            builder.method(method, body)
        } else {
            builder.method(method, null)
        }

        return builder.build()
    }

    // Fetch tickets from Supabase or Fallback
    suspend fun getTickets(): List<Ticket> = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            return@withContext _localTickets.value
        }

        try {
            // We order by created_at ascending so that oldest comes first
            // But we will fetch all and sort them or let the DB sort them.
            // We'll filter/order on client side or let REST API sort by created_at.asc
            val request = buildRequest("/rest/v1/tickets?select=*&order=created_at.asc", "GET")
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error fetching tickets: ${response.code} $errMsg")
                    _connectionStatus.value = "Erro Supabase (${response.code})"
                    _lastError.value = "Erro ao buscar senhas: ${response.code} $errMsg"
                    return@withContext _localTickets.value
                }

                _connectionStatus.value = "Conectado ao Supabase"
                _lastError.value = null
                val bodyString = response.body?.string() ?: "[]"
                val tickets = ticketListAdapter.fromJson(bodyString) ?: emptyList()
                
                // Sync local state as cache
                _localTickets.value = tickets
                return@withContext tickets
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception fetching tickets: ${e.message}")
            _connectionStatus.value = "Erro de Rede"
            _lastError.value = "Erro de rede ao buscar senhas: ${e.message}"
            return@withContext _localTickets.value
        }
    }

    // Insert ticket
    suspend fun insertTicket(ticket: Ticket): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            val current = _localTickets.value.toMutableList()
            current.add(ticket)
            _localTickets.value = current
            return@withContext true
        }

        try {
            val json = ticketAdapter.toJson(ticket)
            val request = buildRequest("/rest/v1/tickets", "POST", json)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error inserting ticket: ${response.code} $errMsg")
                    _lastError.value = "Erro ao salvar senha no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                // Refresh local state cache
                getTickets()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception inserting ticket: ${e.message}")
            _lastError.value = "Erro de rede ao salvar senha: ${e.message}"
            return@withContext false
        }
    }

    // Update ticket
    suspend fun updateTicket(idSenha: String, updatedStatus: String, updatedDestino: String?): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            val current = _localTickets.value.map {
                if (it.id_senha == idSenha) {
                    it.copy(status = updatedStatus, destino = updatedDestino)
                } else {
                    it
                }
            }
            _localTickets.value = current
            return@withContext true
        }

        try {
            // Build simple patch JSON
            val patchData = mutableMapOf<String, Any?>("status" to updatedStatus)
            if (updatedDestino != null) {
                patchData["destino"] = updatedDestino
            }
            val moshiMapAdapter = moshi.adapter<Map<String, Any?>>(Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java))
            val json = moshiMapAdapter.toJson(patchData)

            val request = buildRequest("/rest/v1/tickets?id_senha=eq.$idSenha", "PATCH", json)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error updating ticket: ${response.code} $errMsg")
                    _lastError.value = "Erro ao atualizar senha no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                // Refresh local state cache
                getTickets()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception updating ticket: ${e.message}")
            _lastError.value = "Erro de rede ao atualizar senha: ${e.message}"
            return@withContext false
        }
    }

    // Reset database / delete all
    suspend fun clearAllTickets(): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            _localTickets.value = emptyList()
            return@withContext true
        }

        try {
            // Delete with wildcard condition to delete all
            val request = buildRequest("/rest/v1/tickets?id_senha=neq.0", "DELETE")
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error clearing tickets: ${response.code} $errMsg")
                    _lastError.value = "Erro ao limpar senhas no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                _localTickets.value = emptyList()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception clearing tickets: ${e.message}")
            _lastError.value = "Erro de rede ao limpar senhas: ${e.message}"
            return@withContext false
        }
    }

    // Fetch operators from Supabase or Fallback
    suspend fun getOperators(): List<Operador> = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            return@withContext _localOperators.value
        }

        try {
            val request = buildRequest("/rest/v1/operadores?select=*&order=id.asc", "GET")
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error fetching operators: ${response.code} $errMsg")
                    _lastError.value = "Erro ao buscar operadores: ${response.code} $errMsg"
                    return@withContext _localOperators.value
                }

                _lastError.value = null
                val bodyString = response.body?.string() ?: "[]"
                val operators = operadorListAdapter.fromJson(bodyString) ?: emptyList()
                
                // Sync local state as cache
                _localOperators.value = operators
                return@withContext operators
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception fetching operators: ${e.message}")
            _lastError.value = "Erro de rede ao buscar operadores: ${e.message}"
            return@withContext _localOperators.value
        }
    }

    // Insert operator
    suspend fun insertOperator(operator: Operador): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            val current = _localOperators.value.toMutableList()
            current.add(operator)
            _localOperators.value = current
            return@withContext true
        }

        try {
            val json = operadorAdapter.toJson(operator)
            val request = buildRequest("/rest/v1/operadores", "POST", json)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error inserting operator: ${response.code} $errMsg")
                    _lastError.value = "Erro ao salvar operador no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                getOperators()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception inserting operator: ${e.message}")
            _lastError.value = "Erro de rede ao salvar operador: ${e.message}"
            return@withContext false
        }
    }

    // Update operator
    suspend fun updateOperator(id: String, updatedAtendedor: String, updatedFoto: String, updatedStatus: String): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            val current = _localOperators.value.map {
                if (it.id == id) {
                    it.copy(atendedor = updatedAtendedor, foto = updatedFoto, status = updatedStatus)
                } else {
                    it
                }
            }
            _localOperators.value = current
            return@withContext true
        }

        try {
            val patchData = mapOf(
                "atendedor" to updatedAtendedor,
                "foto" to updatedFoto,
                "status" to updatedStatus
            )
            val moshiMapAdapter = moshi.adapter<Map<String, Any?>>(Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java))
            val json = moshiMapAdapter.toJson(patchData)

            val request = buildRequest("/rest/v1/operadores?id=eq.$id", "PATCH", json)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error updating operator: ${response.code} $errMsg")
                    _lastError.value = "Erro ao editar operador no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                getOperators()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception updating operator: ${e.message}")
            _lastError.value = "Erro de rede ao editar operador: ${e.message}"
            return@withContext false
        }
    }

    // Delete operator
    suspend fun deleteOperator(id: String): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            val current = _localOperators.value.filterNot { it.id == id }
            _localOperators.value = current
            return@withContext true
        }

        try {
            val request = buildRequest("/rest/v1/operadores?id=eq.$id", "DELETE")
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error deleting operator: ${response.code} $errMsg")
                    _lastError.value = "Erro ao deletar operador no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                getOperators()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception deleting operator: ${e.message}")
            _lastError.value = "Erro de rede ao deletar operador: ${e.message}"
            return@withContext false
        }
    }

    // Clear all operators
    suspend fun clearAllOperators(): Boolean = withContext(Dispatchers.IO) {
        if (!_isConfigured.value) {
            _localOperators.value = emptyList()
            return@withContext true
        }

        try {
            val request = buildRequest("/rest/v1/operadores?id=neq.0", "DELETE")
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = response.body?.string() ?: ""
                    Log.e("Supabase", "Error clearing operators: ${response.code} $errMsg")
                    _lastError.value = "Erro ao limpar operadores no Supabase: ${response.code} $errMsg"
                    return@withContext false
                }
                _lastError.value = null
                _localOperators.value = emptyList()
                return@withContext true
            }
        } catch (e: Exception) {
            Log.e("Supabase", "Network exception clearing operators: ${e.message}")
            _lastError.value = "Erro de rede ao limpar operadores: ${e.message}"
            return@withContext false
        }
    }
}
