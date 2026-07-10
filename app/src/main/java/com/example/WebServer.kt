package com.example

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class WebServer(
    private val context: Context,
    private val ticketProvider: () -> List<Ticket>,
    private val operatorProvider: () -> List<Operador>,
    private val configProvider: () -> Map<String, Any?>,
    private val onRegisterTicket: (nome: String, customId: String, operador: String?) -> Boolean,
    private val onCallNext: (destino: String) -> Unit,
    private val onUpdateTicket: (idSenha: String, status: String, destino: String?) -> Unit,
    private val onRecallTicket: (ticketId: String, destino: String) -> Unit,
    private val onClearQueue: () -> Unit,
    private val onRegisterOperator: (atendedor: String, foto: String, status: String) -> Unit,
    private val onUpdateOperator: (id: String, atendedor: String, foto: String, status: String) -> Unit,
    private val onDeleteOperator: (id: String) -> Unit,
    private val onSaveConfig: (url: String, key: String) -> Unit,
    private val onClearConfig: () -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val executor = Executors.newFixedThreadPool(4)
    private val serverDispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    private val _serverIp = MutableStateFlow<String?>("0.0.0.0")
    val serverIp: StateFlow<String?> = _serverIp.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    fun start(port: Int = 8080) {
        if (_isRunning.value) return
        _isRunning.value = true
        _serverIp.value = getLocalIpAddress()

        serverJob = scope.launch(serverDispatcher) {
            try {
                serverSocket = ServerSocket(port).apply {
                    reuseAddress = true
                }
                Log.d("WebServer", "Server started on port $port")
                while (_isRunning.value) {
                    val socket = serverSocket?.accept() ?: break
                    scope.launch(Dispatchers.IO) {
                        handleClient(socket)
                    }
                }
            } catch (e: Exception) {
                Log.e("WebServer", "Server exception: ${e.message}")
            } finally {
                stop()
            }
        }
    }

    fun stop() {
        if (!_isRunning.value) return
        _isRunning.value = false
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            Log.e("WebServer", "Error closing socket: ${e.message}")
        }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        _serverIp.value = null
    }

    private fun parseJsonValue(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]*)\"".toRegex()
        val match = pattern.find(json)
        if (match != null) {
            return match.groupValues[1]
        }
        val patternNoQuotes = "\"$key\"\\s*:\\s*([^,\\s}]*)".toRegex()
        val matchNoQuotes = patternNoQuotes.find(json)
        val value = matchNoQuotes?.groupValues?.get(1)?.trim()?.removeSurrounding("\"")
        return if (value == "null") null else value
    }

    private fun handleClient(socket: Socket) {
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val output = socket.getOutputStream()

            val requestLine = reader.readLine() ?: return
            Log.d("WebServer", "Request: $requestLine")

            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                send404(output)
                return
            }

            val method = parts[0]
            val path = parts[1]
            val cleanPath = if (path.contains("?")) path.substringBefore("?") else path

            // Read headers to get content length
            var contentLength = 0
            var line: String? = reader.readLine()
            while (!line.isNullOrEmpty()) {
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substring(15).trim().toIntOrNull() ?: 0
                }
                line = reader.readLine()
            }

            // Read body
            val body = if (contentLength > 0) {
                val charArray = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = reader.read(charArray, read, contentLength - read)
                    if (r == -1) break
                    read += r
                }
                String(charArray)
            } else ""

            when {
                method == "GET" && cleanPath == "/" -> {
                    sendHtmlResponse(output)
                }
                method == "GET" && cleanPath == "/api/tickets" -> {
                    sendJsonResponse(output, getTicketsJson())
                }
                method == "GET" && cleanPath == "/api/operators" -> {
                    sendJsonResponse(output, getOperatorsJson())
                }
                method == "GET" && cleanPath == "/api/config" -> {
                    sendJsonResponse(output, getConfigJson())
                }
                method == "POST" && cleanPath == "/api/ticket/create" -> {
                    val nome = parseJsonValue(body, "nome") ?: ""
                    val customId = parseJsonValue(body, "id_senha") ?: ""
                    val operador = parseJsonValue(body, "operador")
                    val result = onRegisterTicket(nome, customId, operador)
                    sendJsonResponse(output, """{"success": $result}""")
                }
                method == "POST" && cleanPath == "/api/ticket/call-next" -> {
                    val destino = parseJsonValue(body, "destino") ?: "Guichê"
                    onCallNext(destino)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/ticket/update" -> {
                    val idSenha = parseJsonValue(body, "id_senha") ?: ""
                    val status = parseJsonValue(body, "status") ?: ""
                    val destino = parseJsonValue(body, "destino")
                    onUpdateTicket(idSenha, status, destino)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/ticket/recall" -> {
                    val idSenha = parseJsonValue(body, "id_senha") ?: ""
                    val destino = parseJsonValue(body, "destino") ?: "Guichê"
                    onRecallTicket(idSenha, destino)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/queue/clear" -> {
                    onClearQueue()
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/operator/create" -> {
                    val atendedor = parseJsonValue(body, "atendedor") ?: ""
                    val foto = parseJsonValue(body, "foto") ?: "avatar_1"
                    val status = parseJsonValue(body, "status") ?: "Ativo"
                    onRegisterOperator(atendedor, foto, status)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/operator/update" -> {
                    val id = parseJsonValue(body, "id") ?: ""
                    val atendedor = parseJsonValue(body, "atendedor") ?: ""
                    val foto = parseJsonValue(body, "foto") ?: "avatar_1"
                    val status = parseJsonValue(body, "status") ?: "Ativo"
                    onUpdateOperator(id, atendedor, foto, status)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/operator/delete" -> {
                    val id = parseJsonValue(body, "id") ?: ""
                    onDeleteOperator(id)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/config/save" -> {
                    val url = parseJsonValue(body, "url") ?: ""
                    val key = parseJsonValue(body, "key") ?: ""
                    onSaveConfig(url, key)
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "POST" && cleanPath == "/api/config/clear" -> {
                    onClearConfig()
                    sendJsonResponse(output, """{"success": true}""")
                }
                method == "OPTIONS" -> {
                    sendCorsPreflight(output)
                }
                else -> {
                    send404(output)
                }
            }
        } catch (e: Exception) {
            Log.e("WebServer", "Client handling exception: ${e.message}")
        } finally {
            try {
                socket.close()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    private fun sendHtmlResponse(output: OutputStream) {
        val html = getHtmlDashboard()
        val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${html.toByteArray().size}\r\n" +
                "Connection: close\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "\r\n" +
                html
        output.write(response.toByteArray())
        output.flush()
    }

    private fun getTicketsJson(): String {
        val tickets = ticketProvider()
        val builder = StringBuilder("[")
        tickets.forEachIndexed { index, ticket ->
            val destStr = if (ticket.destino != null) "\"${ticket.destino}\"" else "null"
            val operadorStr = if (ticket.operador != null) "\"${ticket.operador}\"" else "null"
            builder.append(
                """{
                "id_senha": "${ticket.id_senha}",
                "nome": "${ticket.nome}",
                "horario_entrada": "${ticket.horario_entrada}",
                "status": "${ticket.status}",
                "destino": $destStr,
                "operador": $operadorStr
                }""".trimIndent().replace("\n", "")
            )
            if (index < tickets.size - 1) {
                builder.append(",")
            }
        }
        builder.append("]")
        return builder.toString()
    }

    private fun getOperatorsJson(): String {
        val operators = operatorProvider()
        val builder = StringBuilder("[")
        operators.forEachIndexed { index, op ->
            builder.append(
                """{
                "id": "${op.id}",
                "atendedor": "${op.atendedor}",
                "foto": "${op.foto}",
                "status": "${op.status}"
                }""".trimIndent().replace("\n", "")
            )
            if (index < operators.size - 1) {
                builder.append(",")
            }
        }
        builder.append("]")
        return builder.toString()
    }

    private fun getConfigJson(): String {
        val config = configProvider()
        val url = config["url"] as? String ?: ""
        val key = config["key"] as? String ?: ""
        val isConfigured = config["isConfigured"] as? Boolean ?: false
        val connectionStatus = config["connectionStatus"] as? String ?: ""
        val lastError = config["lastError"] as? String ?: "null"
        val lastErrorStr = if (lastError != "null") "\"$lastError\"" else "null"
        val serverIp = config["serverIp"] as? String ?: "0.0.0.0"

        return """{
            "url": "$url",
            "key": "$key",
            "isConfigured": $isConfigured,
            "connectionStatus": "$connectionStatus",
            "lastError": $lastErrorStr,
            "serverIp": "$serverIp"
        }""".trimIndent().replace("\n", "")
    }

    private fun sendJsonResponse(output: OutputStream, json: String) {
        val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${json.toByteArray().size}\r\n" +
                "Connection: close\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS, PATCH, DELETE\r\n" +
                "Access-Control-Allow-Headers: Content-Type, Authorization\r\n" +
                "\r\n" +
                json
        output.write(response.toByteArray())
        output.flush()
    }

    private fun sendCorsPreflight(output: OutputStream) {
        val response = "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS, PATCH, DELETE\r\n" +
                "Access-Control-Allow-Headers: Content-Type, Authorization\r\n" +
                "Connection: close\r\n" +
                "\r\n"
        output.write(response.toByteArray())
        output.flush()
    }

    private fun send404(output: OutputStream) {
        val body = "Not Found"
        val response = "HTTP/1.1 404 Not Found\r\n" +
                "Content-Type: text/plain\r\n" +
                "Content-Length: ${body.length}\r\n" +
                "Connection: close\r\n" +
                "\r\n" +
                body
        output.write(response.toByteArray())
        output.flush()
    }

    private fun getLocalIpAddress(): String? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val element = interfaces.nextElement()
                val addresses = element.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        val host = address.hostAddress
                        if (host != null && (host.startsWith("192.") || host.startsWith("10.") || host.startsWith("172."))) {
                            return host
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("WebServer", "Error getting local IP: ${e.message}")
        }
        return "127.0.0.1"
    }

    private fun getHtmlDashboard(): String {
        return """
<!DOCTYPE html>
<html lang="pt-BR">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Painel de Atendimento Central</title>
    <!-- Tailwind CSS & FontAwesome CDNs -->
    <script src="https://cdn.tailwindcss.com"></script>
    <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.4.0/css/all.min.css">
    <script>
        tailwind.config = {
            theme: {
                extend: {
                    colors: {
                        brand: {
                            bg: '#090d16',
                            card: '#111827',
                            inner: '#1f2937',
                            primary: '#6366f1',
                            success: '#10b981',
                            warning: '#f59e0b',
                            danger: '#ef4444'
                        }
                    }
                }
            }
        }
    </script>
    <style>
        /* Custom scrollbar and minor adjustments */
        ::-webkit-scrollbar { width: 6px; height: 6px; }
        ::-webkit-scrollbar-track { background: #090d16; }
        ::-webkit-scrollbar-thumb { background: #1f2937; border-radius: 3px; }
        .tab-content { display: none; }
        .tab-content.active { display: block; }
    </style>
</head>
<body class="bg-brand-bg text-gray-100 min-h-screen flex flex-col font-sans">

    <!-- TOP HEADER / NAV BAR -->
    <header class="bg-brand-card/90 backdrop-blur-md border-b border-gray-800 sticky top-0 z-50 px-4 py-3 md:px-8 flex flex-col md:flex-row md:justify-between md:items-center gap-4">
        <div class="flex items-center gap-3">
            <div class="w-10 h-10 bg-indigo-600/20 text-indigo-400 rounded-xl flex items-center justify-center text-xl">
                <i class="fa-solid fa-hospital-user"></i>
            </div>
            <div>
                <h1 class="text-lg font-bold tracking-tight">Central de Atendimento</h1>
                <p class="text-xs text-gray-400">Sistema Responsivo de Fila & Senhas</p>
            </div>
        </div>
        
        <!-- Tabs List -->
        <nav class="flex items-center gap-1 overflow-x-auto pb-1 md:pb-0" id="navTabs">
            <button class="px-3 py-1.5 rounded-lg text-xs md:text-sm font-medium transition-colors hover:bg-gray-800 text-gray-300 [&.active]:bg-indigo-600 [&.active]:text-white active" data-tab="tv">
                <i class="fa-solid fa-desktop mr-1.5"></i>Painel TV
            </button>
            <button class="px-3 py-1.5 rounded-lg text-xs md:text-sm font-medium transition-colors hover:bg-gray-800 text-gray-300 [&.active]:bg-indigo-600 [&.active]:text-white" data-tab="totem">
                <i class="fa-solid fa-ticket mr-1.5"></i>Totem
            </button>
            <button class="px-3 py-1.5 rounded-lg text-xs md:text-sm font-medium transition-colors hover:bg-gray-800 text-gray-300 [&.active]:bg-indigo-600 [&.active]:text-white" data-tab="workstation">
                <i class="fa-solid fa-user-doctor mr-1.5"></i>Atendimento
            </button>
            <button class="px-3 py-1.5 rounded-lg text-xs md:text-sm font-medium transition-colors hover:bg-gray-800 text-gray-300 [&.active]:bg-indigo-600 [&.active]:text-white" data-tab="operators">
                <i class="fa-solid fa-users mr-1.5"></i>Operadores
            </button>
            <button class="px-3 py-1.5 rounded-lg text-xs md:text-sm font-medium transition-colors hover:bg-gray-800 text-gray-300 [&.active]:bg-indigo-600 [&.active]:text-white" data-tab="settings">
                <i class="fa-solid fa-sliders mr-1.5"></i>Ajustes
            </button>
        </nav>
        
        <!-- Sync Indicator -->
        <div class="flex items-center gap-2 self-start md:self-auto bg-gray-900 px-3 py-1.5 rounded-lg border border-gray-800 text-xs text-gray-400" id="syncStatus">
            <span class="w-2.5 h-2.5 rounded-full bg-emerald-500 animate-pulse"></span>
            <span>Online</span>
        </div>
    </header>

    <!-- MAIN DASHBOARD CONTENT -->
    <main class="flex-1 p-4 md:p-8 max-w-7xl w-full mx-auto">
        
        <!-- TAB: TV PANEL -->
        <section class="tab-content active" id="tab-tv">
            <div id="soundAlert" class="bg-amber-500/10 border border-amber-500/30 text-amber-300 rounded-xl p-4 mb-6 flex flex-col md:flex-row md:items-center md:justify-between gap-4">
                <div class="flex items-center gap-3">
                    <i class="fa-solid fa-volume-xmark text-xl"></i>
                    <span>Para habilitar avisos sonoros e locuções em tempo real, clique no botão ao lado.</span>
                </div>
                <button class="bg-amber-500 hover:bg-amber-600 text-gray-950 font-bold px-4 py-2 rounded-lg text-xs flex items-center gap-2 transition-colors self-start md:self-auto" onclick="enableAudio()">
                    <i class="fa-solid fa-volume-high"></i> Ativar Áudio
                </button>
            </div>
            
            <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <!-- Huge Active Screen -->
                <div class="lg:col-span-2 bg-brand-card border border-gray-800 rounded-2xl p-8 md:p-12 text-center flex flex-col justify-center items-center shadow-xl relative overflow-hidden min-h-[450px]">
                    <div class="absolute inset-0 bg-indigo-500/5 pointer-events-none" id="tvGlow"></div>
                    <div class="bg-indigo-600/15 text-indigo-400 text-xs font-bold px-4 py-1.5 rounded-full uppercase tracking-widest mb-6">SENHA CHAMADA</div>
                    <div class="text-7xl md:text-9xl font-black text-white tracking-wider mb-6 transition-transform duration-500" id="tvActiveNumber">S-000</div>
                    <div class="text-2xl md:text-3xl font-semibold text-indigo-200 mb-8 max-w-lg truncate" id="tvActiveName">AGUARDANDO CHAMADA</div>
                    <div class="bg-gray-900 border border-gray-800 rounded-xl px-8 py-4 flex flex-col items-center">
                        <span class="text-xs text-gray-400 uppercase tracking-wider mb-1">Dirija-se ao</span>
                        <span class="text-3xl md:text-4xl font-extrabold text-brand-success tracking-wide uppercase" id="tvActiveDest">-</span>
                    </div>
                </div>
                
                <!-- Side Panel (History & Clock) -->
                <div class="flex flex-col gap-6">
                    <!-- Clock Card -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 text-center">
                        <div class="text-4xl font-mono font-bold text-white tracking-widest" id="clockTime">00:00:00</div>
                        <div class="text-xs text-gray-400 mt-2" id="clockDate">01 de Janeiro de 2026</div>
                    </div>
                    
                    <!-- History list -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 flex-1 flex flex-col">
                        <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 mb-4 border-b border-gray-800 pb-3 flex items-center gap-2">
                            <i class="fa-solid fa-history"></i> Histórico Recente
                        </h3>
                        <div class="flex-1 flex flex-col gap-3 overflow-y-auto max-h-[300px]" id="tvHistoryList">
                            <!-- Populated dynamically -->
                        </div>
                    </div>
                </div>
            </div>
        </section>

        <!-- TAB: TOTEM -->
        <section class="tab-content" id="tab-totem">
            <div class="max-w-xl mx-auto bg-brand-card border border-gray-800 rounded-2xl p-6 md:p-8 shadow-xl">
                <div class="text-center mb-8 border-b border-gray-800 pb-6">
                    <div class="w-14 h-14 bg-indigo-600/10 text-indigo-400 rounded-2xl flex items-center justify-center text-3xl mx-auto mb-3">
                        <i class="fa-solid fa-print"></i>
                    </div>
                    <h2 class="text-xl font-bold">Autoatendimento</h2>
                    <p class="text-sm text-gray-400 mt-1">Gere sua senha para iniciar o atendimento</p>
                </div>
                
                <div class="space-y-6">
                    <div>
                        <label class="block text-xs font-semibold text-gray-400 uppercase tracking-wider mb-2" for="totemName">Nome Completo</label>
                        <input type="text" id="totemName" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-4 py-3 text-white focus:outline-none focus:border-indigo-500 transition-colors" placeholder="Digite seu nome (Opcional)">
                    </div>
                    
                    <div>
                        <label class="block text-xs font-semibold text-gray-400 uppercase tracking-wider mb-3">Tipo de Senha</label>
                        <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
                            <!-- Normal option -->
                            <div class="bg-brand-inner border border-gray-700 hover:border-indigo-500 cursor-pointer rounded-xl p-4 transition-all [&.active]:border-2 [&.active]:border-indigo-500 select-none active" id="optionNormal" onclick="selectTotemType('Normal')">
                                <div class="flex items-center justify-between mb-2">
                                    <span class="text-xs font-bold text-indigo-400 uppercase">Normal</span>
                                    <i class="fa-solid fa-user text-gray-400"></i>
                                </div>
                                <h4 class="text-sm font-semibold text-white">Geral</h4>
                                <p class="text-xs text-gray-400 mt-1">Consultas gerais e triagem padrão</p>
                            </div>
                            <!-- Priority option -->
                            <div class="bg-brand-inner border border-gray-700 hover:border-amber-500 cursor-pointer rounded-xl p-4 transition-all [&.active]:border-2 [&.active]:border-amber-500 select-none" id="optionPriority" onclick="selectTotemType('Prioritario')">
                                <div class="flex items-center justify-between mb-2">
                                    <span class="text-xs font-bold text-amber-400 uppercase">Prioritário</span>
                                    <i class="fa-solid fa-wheelchair text-gray-400"></i>
                                </div>
                                <h4 class="text-sm font-semibold text-white">Preferencial</h4>
                                <p class="text-xs text-gray-400 mt-1">Idosos, gestantes, PCD ou colo</p>
                            </div>
                        </div>
                    </div>
                    
                    <button class="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-bold py-4 rounded-xl transition-colors shadow-lg shadow-indigo-600/20 text-center" onclick="generateTicketFromTotem()">
                        <i class="fa-solid fa-print mr-2"></i> IMPRIMIR SENHA
                    </button>
                </div>
            </div>
            
            <!-- CONFIRMATION MODAL -->
            <div class="fixed inset-0 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4 z-[100] hidden" id="ticketModal">
                <div class="bg-white text-gray-950 rounded-2xl max-w-sm w-full p-6 text-center shadow-2xl border border-gray-200">
                    <div class="text-emerald-500 text-4xl mb-3"><i class="fa-solid fa-circle-check"></i></div>
                    <h3 class="text-lg font-bold text-gray-900">Senha Impressa!</h3>
                    
                    <!-- Paper Ticket Mimic -->
                    <div class="border-2 border-dashed border-gray-300 rounded-xl p-4 my-4 font-mono text-left bg-gray-50 relative">
                        <div class="text-center font-bold text-xs tracking-widest text-gray-400 border-b pb-2 mb-3">TICKET DE ATENDIMENTO</div>
                        <div class="text-4xl font-extrabold text-center text-indigo-600 my-2" id="modalTicketCode">S-001</div>
                        <div class="space-y-1 text-xs text-gray-600 mt-4">
                            <div><span>Nome:</span> <strong id="modalTicketName" class="text-gray-900">-</strong></div>
                            <div><span>Hora:</span> <span id="modalTicketTime">-</span></div>
                            <div><span>Tipo:</span> <span id="modalTicketType">-</span></div>
                        </div>
                        <div class="text-center text-[10px] text-gray-400 mt-4 border-t pt-2">Aguarde sua chamada no monitor.</div>
                    </div>
                    
                    <button class="w-full bg-gray-900 hover:bg-black text-white font-bold py-3 rounded-xl transition-colors" onclick="closeTicketModal()">
                        FECHAR
                    </button>
                </div>
            </div>
        </section>

        <!-- TAB: WORKSTATION -->
        <section class="tab-content" id="tab-workstation">
            <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <!-- Left: Operator Settings & Workstation Control -->
                <div class="lg:col-span-1 space-y-6">
                    <!-- Identity card -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 shadow-xl">
                        <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 mb-4 flex items-center gap-2"><i class="fa-solid fa-address-card"></i> Identificação</h3>
                        <div class="space-y-4">
                            <div>
                                <label class="block text-xs text-gray-400 mb-1.5" for="workstationOperator">Atendente / Operador</label>
                                <select id="workstationOperator" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2.5 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors">
                                    <!-- Dynamic -->
                                </select>
                            </div>
                            <div>
                                <label class="block text-xs text-gray-400 mb-1.5" for="workstationDest">Posto / Mesa / Guichê</label>
                                <input type="text" id="workstationDest" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2.5 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors" value="Guichê 1">
                            </div>
                        </div>
                    </div>
                    
                    <!-- Calling area -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 text-center shadow-xl">
                        <button class="w-full bg-indigo-600 hover:bg-indigo-700 text-white font-bold py-4 rounded-xl transition-colors shadow-lg shadow-indigo-600/20 text-center flex items-center justify-center gap-2" onclick="callNextTicket()">
                            <i class="fa-solid fa-bullhorn text-lg"></i> CHAMAR PRÓXIMO DA FILA
                        </button>
                        
                        <div class="mt-6 border-t border-gray-800 pt-6">
                            <span class="text-xs text-gray-400 uppercase tracking-wider block mb-2">SENHA ATIVA EM SEU GUICHÊ</span>
                            <div class="text-5xl font-extrabold text-white tracking-wide" id="workstationActiveNum">-</div>
                            <div class="text-sm text-gray-400 mt-1 truncate" id="workstationActiveName">Sem atendimento ativo</div>
                            
                            <!-- Actions on current active ticket -->
                            <div class="grid grid-cols-3 gap-2 mt-6 hidden" id="workstationActions">
                                <button class="bg-amber-600 hover:bg-amber-700 text-white text-xs font-semibold py-2 px-1 rounded-lg transition-colors" onclick="recallActiveTicket()">
                                    <i class="fa-solid fa-volume-high block text-base mb-1"></i>Rechamar
                                </button>
                                <button class="bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold py-2 px-1 rounded-lg transition-colors" onclick="completeActiveTicket()">
                                    <i class="fa-solid fa-check block text-base mb-1"></i>Concluir
                                </button>
                                <button class="bg-rose-600 hover:bg-rose-700 text-white text-xs font-semibold py-2 px-1 rounded-lg transition-colors" onclick="noShowActiveTicket()">
                                    <i class="fa-solid fa-user-slash block text-base mb-1"></i>Ausente
                                </button>
                            </div>
                        </div>
                    </div>
                </div>
                
                <!-- Right: Queues (Waiting and Called) -->
                <div class="lg:col-span-2 space-y-6">
                    <!-- Waiting lists -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl shadow-xl overflow-hidden flex flex-col min-h-[250px]">
                        <div class="px-6 py-4 border-b border-gray-800 flex justify-between items-center bg-gray-900/40">
                            <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 flex items-center gap-2"><i class="fa-solid fa-clock"></i> Fila de Espera</h3>
                            <span class="bg-indigo-600/10 text-indigo-400 text-xs font-bold px-2.5 py-1 rounded-full border border-indigo-500/20" id="waitingCountBadge">0 Senhas</span>
                        </div>
                        <div class="flex-1 overflow-x-auto max-h-[260px]">
                            <table class="w-full text-left border-collapse">
                                <thead class="bg-gray-900/20 text-xs text-gray-400 border-b border-gray-800">
                                    <tr>
                                        <th class="px-6 py-3">Senha</th>
                                        <th class="px-6 py-3">Nome</th>
                                        <th class="px-6 py-3">Hora de Entrada</th>
                                        <th class="px-6 py-3 text-right">Ação</th>
                                    </tr>
                                </thead>
                                <tbody class="divide-y divide-gray-800" id="workstationWaitingList">
                                    <!-- Dynamic -->
                                </tbody>
                            </table>
                        </div>
                    </div>
                    
                    <!-- Call history list in operator panel -->
                    <div class="bg-brand-card border border-gray-800 rounded-2xl shadow-xl overflow-hidden flex flex-col min-h-[250px]">
                        <div class="px-6 py-4 border-b border-gray-800 bg-gray-900/40">
                            <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 flex items-center gap-2"><i class="fa-solid fa-check-double"></i> Atendimentos Recentes</h3>
                        </div>
                        <div class="flex-1 overflow-x-auto max-h-[260px]">
                            <table class="w-full text-left border-collapse">
                                <thead class="bg-gray-900/20 text-xs text-gray-400 border-b border-gray-800">
                                    <tr>
                                        <th class="px-6 py-3">Senha</th>
                                        <th class="px-6 py-3">Nome</th>
                                        <th class="px-6 py-3">Posto</th>
                                        <th class="px-6 py-3">Atendente</th>
                                        <th class="px-6 py-3">Status</th>
                                    </tr>
                                </thead>
                                <tbody class="divide-y divide-gray-800" id="workstationHistoryList">
                                    <!-- Dynamic -->
                                </tbody>
                            </table>
                        </div>
                    </div>
                </div>
            </div>
        </section>

        <!-- TAB: OPERATORS -->
        <section class="tab-content" id="tab-operators">
            <div class="grid grid-cols-1 lg:grid-cols-3 gap-6">
                <!-- Left form -->
                <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 shadow-xl h-fit">
                    <h2 class="text-lg font-bold mb-1" id="operatorFormTitle">Registrar Operador</h2>
                    <p class="text-xs text-gray-400 mb-5 border-b border-gray-800 pb-3">Adicione operadores ao sistema</p>
                    <input type="hidden" id="operatorEditId" value="">
                    
                    <div class="space-y-4">
                        <div>
                            <label class="block text-xs text-gray-400 mb-1.5" for="operatorName">Nome do Atendente</label>
                            <input type="text" id="operatorName" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2.5 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors" placeholder="Nome Completo">
                        </div>
                        <div>
                            <label class="block text-xs text-gray-400 mb-2">Avatar / Foto</label>
                            <div class="grid grid-cols-4 gap-2">
                                <div class="bg-brand-inner border border-gray-700 hover:border-indigo-500 rounded-lg p-1 text-center cursor-pointer select-none [&.active]:border-2 [&.active]:border-indigo-500 active" data-avatar="avatar_1" onclick="selectAvatar('avatar_1')">
                                    <img src="https://api.dicebear.com/7.x/adventurer/svg?seed=carlos" class="w-8 h-8 mx-auto" alt="">
                                </div>
                                <div class="bg-brand-inner border border-gray-700 hover:border-indigo-500 rounded-lg p-1 text-center cursor-pointer select-none [&.active]:border-2 [&.active]:border-indigo-500" data-avatar="avatar_2" onclick="selectAvatar('avatar_2')">
                                    <img src="https://api.dicebear.com/7.x/adventurer/svg?seed=beatriz" class="w-8 h-8 mx-auto" alt="">
                                </div>
                                <div class="bg-brand-inner border border-gray-700 hover:border-indigo-500 rounded-lg p-1 text-center cursor-pointer select-none [&.active]:border-2 [&.active]:border-indigo-500" data-avatar="avatar_3" onclick="selectAvatar('avatar_3')">
                                    <img src="https://api.dicebear.com/7.x/adventurer/svg?seed=fernanda" class="w-8 h-8 mx-auto" alt="">
                                </div>
                                <div class="bg-brand-inner border border-gray-700 hover:border-indigo-500 rounded-lg p-1 text-center cursor-pointer select-none [&.active]:border-2 [&.active]:border-indigo-500" data-avatar="avatar_4" onclick="selectAvatar('avatar_4')">
                                    <img src="https://api.dicebear.com/7.x/adventurer/svg?seed=roberto" class="w-8 h-8 mx-auto" alt="">
                                </div>
                            </div>
                        </div>
                        <div>
                            <label class="block text-xs text-gray-400 mb-1.5" for="operatorStatus">Status Inicial</label>
                            <select id="operatorStatus" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2.5 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors">
                                <option value="Ativo">Ativo</option>
                                <option value="Inativo">Inativo</option>
                            </select>
                        </div>
                        
                        <div class="flex items-center gap-2 pt-4">
                            <button class="flex-1 bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold py-3 rounded-xl transition-colors" onclick="saveOperator()">
                                <i class="fa-solid fa-floppy-disk mr-1.5"></i>Salvar
                            </button>
                            <button class="bg-gray-800 hover:bg-gray-700 text-gray-300 text-xs font-bold py-3 px-4 rounded-xl transition-colors hidden" id="btnCancelEdit" onclick="cancelOperatorEdit()">
                                Cancelar
                            </button>
                        </div>
                    </div>
                </div>
                
                <!-- Right Table -->
                <div class="lg:col-span-2 bg-brand-card border border-gray-800 rounded-2xl shadow-xl overflow-hidden flex flex-col min-h-[350px]">
                    <div class="px-6 py-4 border-b border-gray-800 bg-gray-900/40">
                        <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 flex items-center gap-2"><i class="fa-solid fa-users-viewfinder"></i> Atendentes Ativos</h3>
                    </div>
                    <div class="flex-1 overflow-x-auto">
                        <table class="w-full text-left border-collapse">
                            <thead class="bg-gray-900/20 text-xs text-gray-400 border-b border-gray-800">
                                <tr>
                                    <th class="px-6 py-3">Avatar</th>
                                    <th class="px-6 py-3">Nome</th>
                                    <th class="px-6 py-3">Status</th>
                                    <th class="px-6 py-3 text-right">Ações</th>
                                </tr>
                            </thead>
                            <tbody class="divide-y divide-gray-800" id="operatorsTableBody">
                                <!-- Populated dynamically -->
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>
        </section>

        <!-- TAB: SETTINGS -->
        <section class="tab-content hidden" id="tab-settings">
            <div class="grid grid-cols-1 md:grid-cols-2 gap-6">
                <!-- Sync Details -->
                <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 shadow-xl flex flex-col justify-between">
                    <div>
                        <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 mb-4 flex items-center gap-2"><i class="fa-solid fa-network-wired"></i> Servidor Interno</h3>
                        <div class="space-y-3">
                            <div class="flex justify-between items-center text-sm">
                                <span class="text-gray-400">IP Host Local:</span>
                                <strong class="text-white" id="settingsServerIp">0.0.0.0</strong>
                            </div>
                            <div class="flex justify-between items-center text-sm">
                                <span class="text-gray-400">Banco de Dados:</span>
                                <span class="bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 px-2 py-0.5 rounded text-xs font-bold" id="settingsSyncStatus">Conectado</span>
                            </div>
                        </div>
                    </div>
                    <div>
                        <div class="text-xs text-red-400 mt-2 font-semibold" id="settingsSyncError" style="display:none;"></div>
                        <p class="text-[11px] text-gray-500 mt-6 leading-relaxed border-t border-gray-800 pt-3">Os dados de fila e operacionais são sincronizados automaticamente por pooling com o background server em execução.</p>
                    </div>
                </div>
                
                <!-- Supabase details -->
                <div class="bg-brand-card border border-gray-800 rounded-2xl p-6 shadow-xl">
                    <h3 class="text-sm font-bold uppercase tracking-wider text-gray-400 mb-4 flex items-center gap-2"><i class="fa-solid fa-cloud"></i> Configurações do Supabase</h3>
                    <div class="space-y-4">
                        <div>
                            <label class="block text-xs text-gray-400 mb-1" for="settingsUrl">Supabase URL</label>
                            <input type="text" id="settingsUrl" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors" placeholder="https://your-project.supabase.co">
                        </div>
                        <div>
                            <label class="block text-xs text-gray-400 mb-1" for="settingsKey">Supabase Anon Key</label>
                            <input type="password" id="settingsKey" class="w-full bg-brand-inner border border-gray-700 rounded-xl px-3 py-2 text-white text-sm focus:outline-none focus:border-indigo-500 transition-colors" placeholder="API key">
                        </div>
                        <div class="flex items-center gap-2 pt-2">
                            <button class="flex-1 bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold py-2.5 rounded-xl transition-colors" onclick="saveSupabaseConfig()">
                                Salvar Chaves
                            </button>
                            <button class="bg-gray-800 hover:bg-gray-700 text-gray-300 text-xs font-bold py-2.5 px-4 rounded-xl transition-colors" onclick="clearSupabaseConfig()">
                                Desconectar
                            </button>
                        </div>
                    </div>
                </div>
            </div>
            
            <!-- Clear database buttons -->
            <div class="bg-brand-card border border-red-500/20 rounded-2xl p-6 shadow-xl mt-6">
                <h3 class="text-sm font-bold uppercase tracking-wider text-red-400 mb-4 flex items-center gap-2"><i class="fa-solid fa-triangle-exclamation"></i> Zona de Perigo</h3>
                <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div class="bg-brand-inner border border-gray-800 p-4 rounded-xl flex items-center justify-between gap-4">
                        <div>
                            <h4 class="text-xs font-bold text-white uppercase tracking-wide">Limpar Fila de Senhas</h4>
                            <p class="text-[10px] text-gray-400 mt-1">Apaga todas as senhas registradas hoje no banco.</p>
                        </div>
                        <button class="bg-red-600 hover:bg-red-700 text-white text-xs font-bold py-2 px-4 rounded-lg transition-colors" onclick="clearQueueData()">
                            Excluir Fila
                        </button>
                    </div>
                    
                    <div class="bg-brand-inner border border-gray-800 p-4 rounded-xl flex items-center justify-between gap-4">
                        <div>
                            <h4 class="text-xs font-bold text-white uppercase tracking-wide">Deletar Todos os Operadores</h4>
                            <p class="text-[10px] text-gray-400 mt-1">Deleta permanentemente todos os atendentes do sistema.</p>
                        </div>
                        <button class="bg-red-600 hover:bg-red-700 text-white text-xs font-bold py-2 px-4 rounded-lg transition-colors" onclick="clearOperatorsData()">
                            Excluir Operadores
                        </button>
                    </div>
                </div>
            </div>
        </section>
    </main>

    <!-- FOOTER -->
    <footer class="bg-brand-card border-t border-gray-800 py-4 text-center text-xs text-gray-500 mt-8">
        <p>&copy; 2026 Central de Senhas Responsiva. Desenvolvido para Desktop e Dispositivos Móveis.</p>
    </footer>

    <!-- CORE JAVASCRIPT STATE ENGINE -->
    <script>
        // Core local state
        let globalTickets = [];
        let globalOperators = [];
        let totemSelectedType = 'Normal';
        let totemSelectedAvatar = 'avatar_1';
        let isAudioEnabled = false;
        let clientLastSpokenId = null;

        // Dynamic clock
        function updateClock() {
            const now = new Date();
            document.getElementById('clockTime').innerText = now.toLocaleTimeString('pt-BR');
            document.getElementById('clockDate').innerText = now.toLocaleDateString('pt-BR', { day: 'numeric', month: 'long', year: 'numeric' });
        }
        setInterval(updateClock, 1000);
        updateClock();

        // Tabs switching
        document.querySelectorAll('#navTabs button').forEach(button => {
            button.addEventListener('click', () => {
                document.querySelectorAll('#navTabs button').forEach(b => b.classList.remove('active'));
                document.querySelectorAll('.tab-content').forEach(c => c.classList.add('hidden'));
                document.querySelectorAll('.tab-content').forEach(c => c.classList.remove('active'));
                
                button.classList.add('active');
                const tabId = 'tab-' + button.getAttribute('data-tab');
                const tabEl = document.getElementById(tabId);
                tabEl.classList.remove('hidden');
                tabEl.classList.add('active');
            });
        });

        // Totem choices
        function selectTotemType(type) {
            totemSelectedType = type;
            document.getElementById('optionNormal').classList.remove('active');
            document.getElementById('optionPriority').classList.remove('active');
            
            if (type === 'Normal') {
                document.getElementById('optionNormal').classList.add('active');
            } else {
                document.getElementById('optionPriority').classList.add('active');
            }
        }

        // Selected avatar
        function selectAvatar(avatar) {
            totemSelectedAvatar = avatar;
            document.querySelectorAll('[data-avatar]').forEach(el => {
                el.classList.remove('active');
            });
            document.querySelector(`[data-avatar="${'$'}{avatar}"]`).classList.add('active');
        }

        // Web Audio Chime synthesizer
        function playChime() {
            try {
                const ctx = new (window.AudioContext || window.webkitAudioContext)();
                const playNote = (freq, start, duration) => {
                    const osc = ctx.createOscillator();
                    const gain = ctx.createGain();
                    osc.connect(gain);
                    gain.connect(ctx.destination);
                    osc.type = 'triangle';
                    osc.frequency.setValueAtTime(freq, start);
                    gain.gain.setValueAtTime(0, start);
                    gain.gain.linearRampToValueAtTime(0.3, start + 0.05);
                    gain.gain.exponentialRampToValueAtTime(0.001, start + duration);
                    osc.start(start);
                    osc.stop(start + duration);
                };
                const now = ctx.currentTime;
                playNote(523.25, now, 0.4);       // C5
                playNote(659.25, now + 0.15, 0.4); // E5
                playNote(783.99, now + 0.3, 0.5);  // G5
            } catch (e) {
                console.error("Audio synth error", e);
            }
        }

        // Enable browser speech
        function enableAudio() {
            isAudioEnabled = true;
            document.getElementById('soundAlert').classList.add('hidden');
            playChime();
        }

        // Flash screen
        function triggerTvFlashEffect() {
            const glow = document.getElementById('tvGlow');
            glow.classList.add('bg-indigo-500/40');
            setTimeout(() => {
                glow.classList.remove('bg-indigo-500/40');
            }, 1200);
        }

        // Polling loop
        async function fetchState() {
            try {
                // Fetch config
                const resConfig = await fetch('/api/config');
                const config = await resConfig.json();
                
                document.getElementById('settingsServerIp').innerText = config.serverIp || '0.0.0.0';
                document.getElementById('settingsSyncStatus').innerText = config.connectionStatus || 'Local';
                document.getElementById('settingsUrl').value = config.url || '';
                // Only populate password field if empty to avoid overriding user typing
                if (!document.getElementById('settingsKey').value) {
                    document.getElementById('settingsKey').value = config.key || '';
                }

                if (config.lastError) {
                    document.getElementById('settingsSyncError').innerText = config.lastError;
                    document.getElementById('settingsSyncError').style.display = 'block';
                } else {
                    document.getElementById('settingsSyncError').style.display = 'none';
                }
                
                // Fetch operators
                const resOps = await fetch('/api/operators');
                globalOperators = await resOps.json();
                renderOperators();
                
                // Fetch tickets
                const resTickets = await fetch('/api/tickets');
                globalTickets = await resTickets.json();
                renderTickets();
                
            } catch (e) {
                console.error("Network sync polling error", e);
            }
        }

        // Render Operators dropdown & tables
        function renderOperators() {
            // Table
            const body = document.getElementById('operatorsTableBody');
            body.innerHTML = '';
            
            // Dropdown select
            const select = document.getElementById('workstationOperator');
            const currentSelected = select.value;
            select.innerHTML = '<option value="">-- Selecione Atendente --</option>';
            
            globalOperators.forEach(op => {
                // Add option
                const opt = document.createElement('option');
                opt.value = op.id;
                opt.innerText = op.atendedor;
                if (op.id === currentSelected) opt.selected = true;
                select.appendChild(opt);
                
                // Avatar seed based on selection
                let seed = 'carlos';
                if (op.foto === 'avatar_2') seed = 'beatriz';
                else if (op.foto === 'avatar_3') seed = 'fernanda';
                else if (op.foto === 'avatar_4') seed = 'roberto';
                
                // Add row
                const tr = document.createElement('tr');
                tr.className = 'border-b border-gray-800 hover:bg-gray-900/10 transition-colors';
                tr.innerHTML = `
                    <td class="px-6 py-3">
                        <img src="https://api.dicebear.com/7.x/adventurer/svg?seed=${'$'}{seed}" class="w-8 h-8 rounded-full border border-gray-700">
                    </td>
                    <td class="px-6 py-3 font-medium text-white">${'$'}{op.atendedor}</td>
                    <td class="px-6 py-3">
                        <span class="px-2 py-0.5 rounded text-[10px] font-bold ${'$'}{op.status === 'Ativo' ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/20' : 'bg-gray-800 text-gray-400 border border-gray-700'}">${'$'}{op.status}</span>
                    </td>
                    <td class="px-6 py-3 text-right space-x-1">
                        <button class="bg-indigo-600/20 hover:bg-indigo-600 text-indigo-400 hover:text-white px-2.5 py-1 rounded text-xs transition-colors" onclick="editOperator('${'$'}{op.id}', '${'$'}{op.atendedor}', '${'$'}{op.foto}', '${'$'}{op.status}')">
                            <i class="fa-solid fa-pen-to-square"></i>
                        </button>
                        <button class="bg-rose-600/20 hover:bg-rose-600 text-rose-400 hover:text-white px-2.5 py-1 rounded text-xs transition-colors" onclick="deleteOperator('${'$'}{op.id}')">
                            <i class="fa-solid fa-trash-can"></i>
                        </button>
                    </td>
                `;
                body.appendChild(tr);
            });
        }

        // Render ticket queue, tv, workstation
        function renderTickets() {
            // 1. TV SCREEN MAIN RENDER
            const calling = globalTickets.filter(t => t.status === 'Chamado');
            
            if (calling.length > 0) {
                // Latest called ticket is active
                const active = calling[calling.length - 1];
                document.getElementById('tvActiveNumber').innerText = active.id_senha;
                document.getElementById('tvActiveName').innerText = active.nome || 'SEM IDENTIFICAÇÃO';
                document.getElementById('tvActiveDest').innerText = active.destino || 'GUICHÊ';
                
                // Trigger Sound Announcement & Beep
                if (active.id_senha !== clientLastSpokenId) {
                    clientLastSpokenId = active.id_senha;
                    triggerTvFlashEffect();
                    if (isAudioEnabled) {
                        playChime();
                        setTimeout(() => {
                            const utter = new SpeechSynthesisUtterance();
                            const spaced = active.id_senha.split('').join(' ');
                            utter.text = `Senha ${'$'}{spaced}, ${'$'}{active.nome || ''}, por favor dirija-se ao ${'$'}{active.destino || 'atendimento'}`;
                            utter.lang = 'pt-BR';
                            utter.rate = 0.95;
                            window.speechSynthesis.speak(utter);
                        }, 700);
                    }
                }
            } else {
                document.getElementById('tvActiveNumber').innerText = 'S-000';
                document.getElementById('tvActiveName').innerText = 'AGUARDANDO CHAMADA';
                document.getElementById('tvActiveDest').innerText = '-';
            }
            
            // Render TV History list (exclude active called one)
            const tvHistoryList = document.getElementById('tvHistoryList');
            tvHistoryList.innerHTML = '';
            
            // Previous called items
            const prevCalled = calling.slice(0, -1).reverse().slice(0, 4);
            if (prevCalled.length === 0) {
                tvHistoryList.innerHTML = '<div class="text-xs text-gray-500 italic text-center py-6">Sem chamadas anteriores</div>';
            } else {
                prevCalled.forEach(t => {
                    const isPref = t.id_senha.startsWith('P');
                    const item = document.createElement('div');
                    item.className = 'bg-brand-inner border border-gray-800 p-3.5 rounded-xl flex justify-between items-center';
                    item.innerHTML = `
                        <div>
                            <span class="text-sm font-bold ${'$'}{isPref ? 'text-amber-400' : 'text-indigo-400'}">${'$'}{t.id_senha}</span>
                            <span class="text-xs text-gray-300 ml-2 truncate max-w-[120px] inline-block align-middle">${'$'}{t.nome || '-'}</span>
                        </div>
                        <span class="text-[10px] font-bold text-brand-success bg-brand-success/15 border border-brand-success/20 px-2 py-0.5 rounded uppercase tracking-wide">${'$'}{t.destino}</span>
                    `;
                    tvHistoryList.appendChild(item);
                });
            }
            
            // 2. WORKSTATION OPERATOR CODES
            const activeOpId = document.getElementById('workstationOperator').value;
            const activeOpDest = document.getElementById('workstationDest').value;
            
            // Find ticket currently being called by THIS workstation desk
            const currentMyCalling = calling.find(t => t.destino === activeOpDest);
            if (currentMyCalling) {
                document.getElementById('workstationActiveNum').innerText = currentMyCalling.id_senha;
                document.getElementById('workstationActiveName').innerText = currentMyCalling.nome || 'Sem nome';
                document.getElementById('workstationActions').classList.remove('hidden');
            } else {
                document.getElementById('workstationActiveNum').innerText = '-';
                document.getElementById('workstationActiveName').innerText = 'Sem atendimento ativo';
                document.getElementById('workstationActions').classList.add('hidden');
            }
            
            // Render workstation Waiting Queue List
            const waiting = globalTickets.filter(t => t.status === 'Aguardando');
            document.getElementById('waitingCountBadge').innerText = waiting.length + (waiting.length === 1 ? ' Senha' : ' Senhas');
            
            const workstationWaitingList = document.getElementById('workstationWaitingList');
            workstationWaitingList.innerHTML = '';
            if (waiting.length === 0) {
                workstationWaitingList.innerHTML = '<tr><td colspan="4" class="px-6 py-4 text-xs text-gray-500 italic text-center">Fila vazia. Nenhuma senha aguardando.</td></tr>';
            } else {
                waiting.forEach(t => {
                    const isPref = t.id_senha.startsWith('P');
                    const tr = document.createElement('tr');
                    tr.className = 'border-b border-gray-800 hover:bg-gray-900/10 transition-colors';
                    tr.innerHTML = `
                        <td class="px-6 py-3 font-bold ${'$'}{isPref ? 'text-amber-400' : 'text-indigo-400'}">${'$'}{t.id_senha}</td>
                        <td class="px-6 py-3 text-sm text-gray-200">${'$'}{t.nome || '-'}</td>
                        <td class="px-6 py-3 text-xs text-gray-400">${'$'}{t.horario_entrada}</td>
                        <td class="px-6 py-3 text-right">
                            <button class="bg-indigo-600 hover:bg-indigo-700 text-white font-bold px-3 py-1.5 rounded-lg text-xs transition-colors" onclick="callTargetTicket('${'$'}{t.id_senha}')">
                                CHAMAR
                            </button>
                        </td>
                    `;
                    workstationWaitingList.appendChild(tr);
                });
            }
            
            // Render workstation history of Completed/Absent items
            const finished = globalTickets.filter(t => t.status !== 'Aguardando');
            const workstationHistoryList = document.getElementById('workstationHistoryList');
            workstationHistoryList.innerHTML = '';
            if (finished.length === 0) {
                workstationHistoryList.innerHTML = '<tr><td colspan="5" class="px-6 py-4 text-xs text-gray-500 italic text-center">Sem atendimentos concluídos recentemente.</td></tr>';
            } else {
                // Sort by ID or reverse
                finished.reverse().slice(0, 8).forEach(t => {
                    const isPref = t.id_senha.startsWith('P');
                    let badgeColor = 'bg-indigo-600/10 text-indigo-400 border border-indigo-500/20';
                    if (t.status === 'Atendido') badgeColor = 'bg-emerald-500/15 text-emerald-400 border border-emerald-500/20';
                    else if (t.status === 'Ausente') badgeColor = 'bg-rose-500/15 text-rose-400 border border-rose-500/20';
                    
                    const tr = document.createElement('tr');
                    tr.className = 'border-b border-gray-800';
                    tr.innerHTML = `
                        <td class="px-6 py-3 font-bold text-xs ${'$'}{isPref ? 'text-amber-400' : 'text-indigo-400'}">${'$'}{t.id_senha}</td>
                        <td class="px-6 py-3 text-xs text-gray-200 truncate max-w-[100px]">${'$'}{t.nome || '-'}</td>
                        <td class="px-6 py-3 text-xs text-gray-300 font-semibold uppercase">${'$'}{t.destino || '-'}</td>
                        <td class="px-6 py-3 text-xs text-gray-400">${'$'}{t.operador || 'Atendente'}</td>
                        <td class="px-6 py-3">
                            <span class="px-2 py-0.5 rounded text-[9px] font-bold uppercase ${'$'}{badgeColor}">${'$'}{t.status}</span>
                        </td>
                    `;
                    workstationHistoryList.appendChild(tr);
                });
            }
        }

        // Totem Action: Generate
        async function generateTicketFromTotem() {
            const nameInput = document.getElementById('totemName');
            const name = nameInput.value.trim();
            
            // Predict next code
            let prefix = totemSelectedType === 'Normal' ? 'S' : 'P';
            const pattern = new RegExp('^' + prefix + '-(\\d+)');
            const matchNums = globalTickets.map(t => {
                const m = t.id_senha.match(pattern);
                return m ? parseInt(m[1]) : 0;
            });
            const nextNum = Math.max(...matchNums, 0) + 1;
            const nextCode = prefix + '-' + String(nextNum).padStart(3, '0');
            
            try {
                const response = await fetch('/api/ticket/create', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        nome: name || 'Paciente S/Nome',
                        id_senha: nextCode,
                        operador: null
                    })
                });
                const res = await response.json();
                
                if (res.success) {
                    // Show confirmation paper mimic
                    document.getElementById('modalTicketCode').innerText = nextCode;
                    document.getElementById('modalTicketName').innerText = name || 'Anônimo';
                    document.getElementById('modalTicketTime').innerText = new Date().toLocaleTimeString('pt-BR');
                    document.getElementById('modalTicketType').innerText = totemSelectedType === 'Normal' ? 'Normal' : 'Preferencial';
                    
                    document.getElementById('ticketModal').classList.remove('hidden');
                    nameInput.value = '';
                    fetchState();
                } else {
                    alert("Erro ao emitir senha!");
                }
            } catch (err) {
                alert("Erro de comunicação com o servidor.");
            }
        }

        function closeTicketModal() {
            document.getElementById('ticketModal').classList.add('hidden');
        }

        // Call next ticket
        async function callNextTicket() {
            const dest = document.getElementById('workstationDest').value.trim();
            
            if (!dest) {
                alert("Por favor, informe seu Guichê/Mesa!");
                return;
            }
            
            // Find oldest Waiting ticket
            const waiting = globalTickets.filter(t => t.status === 'Aguardando');
            if (waiting.length === 0) {
                alert("Nenhuma senha aguardando na fila de espera.");
                return;
            }
            
            const next = waiting[0];
            callTargetTicket(next.id_senha);
        }

        async function callTargetTicket(idSenha) {
            const dest = document.getElementById('workstationDest').value.trim();
            const opSelect = document.getElementById('workstationOperator');
            const opName = opSelect.options[opSelect.selectedIndex]?.text || '';
            
            if (!dest) {
                alert("Por favor, informe seu Guichê/Mesa!");
                return;
            }
            
            try {
                await fetch('/api/ticket/update', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        id_senha: idSenha,
                        status: 'Chamado',
                        destino: dest,
                        operador: opName
                    })
                });
                fetchState();
            } catch (e) {
                console.error("Error calling ticket", e);
            }
        }

        async function recallActiveTicket() {
            const dest = document.getElementById('workstationDest').value.trim();
            const num = document.getElementById('workstationActiveNum').innerText;
            if (num === '-' || !dest) return;
            
            try {
                await fetch('/api/ticket/recall', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id_senha: num, destino: dest })
                });
                fetchState();
            } catch (e) {
                console.error("Error recalling ticket", e);
            }
        }

        async function completeActiveTicket() {
            const num = document.getElementById('workstationActiveNum').innerText;
            if (num === '-') return;
            
            try {
                await fetch('/api/ticket/update', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id_senha: num, status: 'Atendido' })
                });
                fetchState();
            } catch (e) {
                console.error("Error completing ticket", e);
            }
        }

        async function noShowActiveTicket() {
            const num = document.getElementById('workstationActiveNum').innerText;
            if (num === '-') return;
            
            try {
                await fetch('/api/ticket/update', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id_senha: num, status: 'Ausente' })
                });
                fetchState();
            } catch (e) {
                console.error("Error marking no show", e);
            }
        }

        // Operator form crud
        function editOperator(id, name, avatar, status) {
            document.getElementById('operatorEditId').value = id;
            document.getElementById('operatorName').value = name;
            document.getElementById('operatorStatus').value = status;
            document.getElementById('operatorFormTitle').innerText = 'Editar Operador';
            document.getElementById('btnCancelEdit').classList.remove('hidden');
            selectAvatar(avatar);
        }

        function cancelOperatorEdit() {
            document.getElementById('operatorEditId').value = '';
            document.getElementById('operatorName').value = '';
            document.getElementById('operatorStatus').value = 'Ativo';
            document.getElementById('operatorFormTitle').innerText = 'Registrar Operador';
            document.getElementById('btnCancelEdit').classList.add('hidden');
            selectAvatar('avatar_1');
        }

        async function saveOperator() {
            const id = document.getElementById('operatorEditId').value;
            const name = document.getElementById('operatorName').value.trim();
            const status = document.getElementById('operatorStatus').value;
            
            if (!name) {
                alert("Nome do atendente é obrigatório!");
                return;
            }
            
            const endpoint = id ? '/api/operator/update' : '/api/operator/create';
            const bodyObj = id ? { id, atendedor: name, foto: totemSelectedAvatar, status } : { atendedor: name, foto: totemSelectedAvatar, status };
            
            try {
                const response = await fetch(endpoint, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(bodyObj)
                });
                const res = await response.json();
                if (res.success) {
                    cancelOperatorEdit();
                    fetchState();
                } else {
                    alert("Erro ao salvar operador!");
                }
            } catch (err) {
                alert("Erro de comunicação com o servidor.");
            }
        }

        async function deleteOperator(id) {
            if (!confirm("Deseja realmente deletar este operador?")) return;
            try {
                const response = await fetch('/api/operator/delete', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ id })
                });
                const res = await response.json();
                if (res.success) {
                    fetchState();
                } else {
                    alert("Erro ao deletar!");
                }
            } catch (err) {
                alert("Erro de comunicação.");
            }
        }

        // Settings actions
        async function saveSupabaseConfig() {
            const url = document.getElementById('settingsUrl').value.trim();
            const key = document.getElementById('settingsKey').value.trim();
            
            if (!url || !key) {
                alert("Informe a URL e Anon Key!");
                return;
            }
            
            try {
                await fetch('/api/config/save', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ url, key })
                });
                alert("Configurações salvas e conectando...");
                fetchState();
            } catch (err) {
                alert("Erro.");
            }
        }

        async function clearSupabaseConfig() {
            if (!confirm("Desconectar do Supabase e retornar ao Modo Local?")) return;
            try {
                await fetch('/api/config/clear', { method: 'POST' });
                alert("Desconectado.");
                fetchState();
            } catch (e) {}
        }

        async function clearQueueData() {
            if (!confirm("ATENÇÃO: Deseja realmente esvaziar/limpar TODA a fila de senhas?")) return;
            try {
                await fetch('/api/queue/clear', { method: 'POST' });
                alert("Fila limpa com sucesso!");
                fetchState();
            } catch (e) {}
        }

        async function clearOperatorsData() {
            if (!confirm("ATENÇÃO: Deseja apagar TODOS os operadores cadastrados?")) return;
            try {
                await fetch('/api/operators/clear', { method: 'POST' });
                alert("Operadores excluídos.");
                fetchState();
            } catch (e) {}
        }

        // Start Periodic Polling every 1.5 seconds
        setInterval(fetchState, 1500);
        fetchState();
    </script>
</body>
</html>
        """.trimIndent()
    }
}
