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
    private val ticketProvider: () -> List<Ticket>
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

            // We handle simple CORS so other apps/websites can consume our local API
            when {
                method == "GET" && path == "/" -> {
                    sendHtmlResponse(output)
                }
                method == "GET" && path == "/api/tickets" -> {
                    sendJsonResponse(output)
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

    private fun sendJsonResponse(output: OutputStream) {
        val tickets = ticketProvider()
        val jsonBuilder = StringBuilder("[")
        tickets.forEachIndexed { index, ticket ->
            val destStr = if (ticket.destino != null) "\"${ticket.destino}\"" else "null"
            val operadorStr = if (ticket.operador != null) "\"${ticket.operador}\"" else "null"
            jsonBuilder.append(
                """{
                "id_senha": "${ticket.id_senha}",
                "nome": "${ticket.nome}",
                "horario_entrada": "${ticket.horario_entrada}",
                "status": "${ticket.status}",
                "destino": $destStr,
                "operador": $operadorStr
                }"""
            )
            if (index < tickets.size - 1) {
                jsonBuilder.append(",")
            }
        }
        jsonBuilder.append("]")

        val json = jsonBuilder.toString()
        val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${json.toByteArray().size}\r\n" +
                "Connection: close\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "\r\n" +
                json
        output.write(response.toByteArray())
        output.flush()
    }

    private fun sendCorsPreflight(output: OutputStream) {
        val response = "HTTP/1.1 204 No Content\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Methods: GET, OPTIONS\r\n" +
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
    <title>Painel de Chamadas de Senha</title>
    <style>
        :root {
            --primary: #6366f1;
            --primary-glow: rgba(99, 102, 241, 0.4);
            --background: #090d16;
            --surface: #131c31;
            --surface-card: #1e294b;
            --text: #f8fafc;
            --text-secondary: #94a3b8;
            --success: #10b981;
            --accent: #f43f5e;
            --accent-glow: rgba(244, 63, 94, 0.3);
            --warning: #f59e0b;
            --warning-glow: rgba(245, 158, 11, 0.35);
            --card-border: rgba(255, 255, 255, 0.08);
        }

        * {
            box-sizing: border-box;
            margin: 0;
            padding: 0;
            font-family: 'Inter', system-ui, -apple-system, sans-serif;
        }

        body {
            background-color: var(--background);
            color: var(--text);
            min-height: 100vh;
            display: flex;
            flex-direction: column;
            overflow-x: hidden;
        }

        /* Banner de Status de Conexão */
        .conn-banner {
            background-color: #ef4444;
            color: white;
            text-align: center;
            padding: 6px;
            font-size: 13px;
            font-weight: 600;
            display: none;
            position: fixed;
            top: 0;
            left: 0;
            width: 100%;
            z-index: 1000;
            box-shadow: 0 2px 4px rgba(0,0,0,0.2);
        }

        header {
            background: linear-gradient(135deg, var(--surface) 0%, #0d1321 100%);
            padding: 24px 40px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            border-bottom: 1px solid var(--card-border);
            box-shadow: 0 10px 30px rgba(0, 0, 0, 0.25);
        }

        .logo-section {
            display: flex;
            flex-direction: column;
            gap: 4px;
        }

        .logo {
            font-size: 26px;
            font-weight: 850;
            color: #fff;
            display: flex;
            align-items: center;
            gap: 12px;
            letter-spacing: 0.5px;
            text-transform: uppercase;
        }

        .logo svg {
            color: var(--primary);
            filter: drop-shadow(0 0 8px var(--primary-glow));
        }

        .subtitle {
            font-size: 13px;
            color: var(--text-secondary);
            font-weight: 500;
            letter-spacing: 1.5px;
            text-transform: uppercase;
        }

        .header-controls {
            display: flex;
            gap: 16px;
            align-items: center;
        }

        .btn-control {
            background: rgba(255, 255, 255, 0.05);
            border: 1px solid var(--card-border);
            color: var(--text);
            padding: 10px 18px;
            border-radius: 12px;
            cursor: pointer;
            font-size: 14px;
            font-weight: 600;
            display: flex;
            align-items: center;
            gap: 8px;
            transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
        }

        .btn-control:hover {
            background: rgba(255, 255, 255, 0.1);
            transform: translateY(-2px);
            border-color: rgba(255, 255, 255, 0.2);
        }

        .btn-control:active {
            transform: translateY(0);
        }

        .btn-primary-control {
            background: rgba(99, 102, 241, 0.15);
            border-color: rgba(99, 102, 241, 0.4);
            color: #a5b4fc;
        }

        .btn-primary-control:hover {
            background: rgba(99, 102, 241, 0.25);
            border-color: var(--primary);
        }

        .clock {
            font-size: 26px;
            font-weight: 700;
            color: #fff;
            font-variant-numeric: tabular-nums;
            background: rgba(255, 255, 255, 0.04);
            padding: 8px 16px;
            border-radius: 12px;
            border: 1px solid var(--card-border);
        }

        main {
            flex: 1;
            display: grid;
            grid-template-columns: 1.5fr 1fr;
            gap: 32px;
            padding: 32px 40px;
            max-height: calc(100vh - 100px);
        }

        @media (max-width: 1024px) {
            main {
                grid-template-columns: 1fr;
                max-height: none;
                overflow-y: auto;
            }
        }

        /* Container Chamada Principal */
        .current-call-section {
            background: radial-gradient(circle at top left, #1e294b 0%, var(--surface) 100%);
            border-radius: 28px;
            border: 1px solid var(--card-border);
            display: flex;
            flex-direction: column;
            justify-content: space-between;
            align-items: center;
            padding: 48px;
            position: relative;
            overflow: hidden;
            box-shadow: 0 20px 50px rgba(0, 0, 0, 0.3);
            text-align: center;
            min-height: 480px;
        }

        .current-call-section::before {
            content: '';
            position: absolute;
            top: 0;
            left: 0;
            width: 100%;
            height: 8px;
            background: linear-gradient(90deg, var(--primary), var(--accent));
        }

        .current-header {
            display: flex;
            flex-direction: column;
            align-items: center;
            gap: 12px;
        }

        .current-title {
            font-size: 16px;
            color: var(--text-secondary);
            text-transform: uppercase;
            font-weight: 700;
            letter-spacing: 5px;
        }

        /* Badges de Tipo de Senha */
        .badge {
            font-size: 13px;
            font-weight: 750;
            padding: 6px 14px;
            border-radius: 50px;
            text-transform: uppercase;
            letter-spacing: 1px;
            display: inline-flex;
            align-items: center;
            gap: 6px;
            box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
        }

        .badge-normal {
            background-color: rgba(99, 102, 241, 0.15);
            color: #a5b4fc;
            border: 1px solid rgba(99, 102, 241, 0.3);
        }

        .badge-priority {
            background-color: rgba(245, 158, 11, 0.15);
            color: #fcd34d;
            border: 1px solid rgba(245, 158, 11, 0.3);
            box-shadow: 0 0 20px rgba(245, 158, 11, 0.2);
            animation: pulse-glow 1.5s infinite alternate;
        }

        @keyframes pulse-glow {
            from { box-shadow: 0 0 10px rgba(245, 158, 11, 0.15); }
            to { box-shadow: 0 0 25px rgba(245, 158, 11, 0.35); }
        }

        .current-number-wrapper {
            margin: 16px 0;
            position: relative;
        }

        .current-number {
            font-size: clamp(90px, 16vw, 210px);
            font-weight: 900;
            color: #fff;
            line-height: 1.0;
            letter-spacing: -2px;
            text-shadow: 0 0 50px rgba(255, 255, 255, 0.15);
            animation: zoomPulse 2s infinite alternate;
        }

        .current-call-section.has-call .current-number {
            color: var(--accent);
            text-shadow: 0 0 60px rgba(244, 63, 94, 0.4);
        }

        .current-info-footer {
            width: 100%;
            display: flex;
            flex-direction: column;
            align-items: center;
            gap: 16px;
        }

        .current-name {
            font-size: clamp(24px, 4vw, 42px);
            font-weight: 750;
            color: var(--text);
            text-align: center;
            max-width: 90%;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
        }

        .current-dest-card {
            background-color: rgba(99, 102, 241, 0.08);
            border: 2px solid var(--primary);
            color: #fff;
            padding: 16px 56px;
            border-radius: 20px;
            font-size: clamp(24px, 3.5vw, 40px);
            font-weight: 800;
            letter-spacing: 1.5px;
            text-transform: uppercase;
            box-shadow: 0 12px 30px rgba(99, 102, 241, 0.25);
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 12px;
        }

        .current-operator {
            font-size: 15px;
            color: var(--text-secondary);
            font-weight: 500;
            display: flex;
            align-items: center;
            gap: 8px;
        }

        /* Histórico Lateral */
        .history-section {
            background: linear-gradient(135deg, var(--surface) 0%, #0d1321 100%);
            border-radius: 28px;
            border: 1px solid var(--card-border);
            padding: 36px;
            display: flex;
            flex-direction: column;
            box-shadow: 0 20px 50px rgba(0, 0, 0, 0.3);
            max-height: 100%;
        }

        .history-title {
            font-size: 20px;
            font-weight: 750;
            color: #fff;
            margin-bottom: 24px;
            padding-bottom: 16px;
            border-bottom: 1px solid var(--card-border);
            letter-spacing: 0.5px;
            display: flex;
            justify-content: space-between;
            align-items: center;
        }

        .history-list {
            flex: 1;
            display: flex;
            flex-direction: column;
            gap: 16px;
            overflow-y: auto;
            padding-right: 4px;
        }

        .history-list::-webkit-scrollbar {
            width: 6px;
        }
        .history-list::-webkit-scrollbar-thumb {
            background-color: rgba(255, 255, 255, 0.1);
            border-radius: 10px;
        }

        .history-item {
            background-color: rgba(255, 255, 255, 0.02);
            border: 1px solid var(--card-border);
            border-radius: 18px;
            padding: 18px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
            animation: slideIn 0.35s ease forwards;
        }

        .history-item:hover {
            border-color: var(--primary);
            background-color: rgba(99, 102, 241, 0.04);
            transform: translateX(-6px);
        }

        .history-info {
            display: flex;
            flex-direction: column;
            gap: 6px;
        }

        .history-number-row {
            display: flex;
            align-items: center;
            gap: 12px;
        }

        .history-number {
            font-size: 26px;
            font-weight: 800;
            color: #fff;
        }

        .history-badge {
            font-size: 11px;
            padding: 2px 8px;
        }

        .history-name {
            font-size: 15px;
            color: var(--text-secondary);
            font-weight: 500;
            max-width: 200px;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
        }

        .history-dest {
            font-size: 18px;
            font-weight: 750;
            color: var(--success);
            background-color: rgba(16, 185, 129, 0.1);
            padding: 10px 18px;
            border-radius: 14px;
            border: 1px solid rgba(16, 185, 129, 0.2);
            text-transform: uppercase;
        }

        .no-call {
            font-size: 16px;
            color: var(--text-secondary);
            text-align: center;
            padding: 48px 0;
            display: flex;
            flex-direction: column;
            align-items: center;
            gap: 12px;
        }

        .no-call svg {
            color: var(--text-secondary);
            opacity: 0.3;
        }

        /* Animations */
        @keyframes zoomPulse {
            from { transform: scale(0.96); }
            to { transform: scale(1.04); }
        }

        @keyframes slideIn {
            from { opacity: 0; transform: translateY(12px); }
            to { opacity: 1; transform: translateY(0); }
        }

        /* Flash screen effect on new call */
        .flash-active {
            animation: flashBg 0.6s ease 5;
        }

        @keyframes flashBg {
            0%, 100% { background: radial-gradient(circle at top left, #1e294b 0%, var(--surface) 100%); }
            50% { background: radial-gradient(circle at top left, #4f46e5 0%, #1e1b4b 100%); }
        }

        /* Footer com informações */
        footer {
            text-align: center;
            padding: 24px;
            font-size: 13px;
            color: var(--text-secondary);
            border-top: 1px solid var(--card-border);
            margin-top: auto;
        }
    </style>
</head>
<body>

    <div id="connBanner" class="conn-banner">
        ⚠️ Conexão perdida com o aplicativo. Tentando reconectar...
    </div>

    <header>
        <div class="logo-section">
            <div class="logo">
                <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="2" y="3" width="20" height="14" rx="2" ry="2"/>
                    <line x1="8" y1="21" x2="16" y2="21"/>
                    <line x1="12" y1="17" x2="12" y2="21"/>
                </svg>
                Painel de Atendimento
            </div>
            <div class="subtitle">Monitor de Chamadas em Tempo Real</div>
        </div>
        <div class="header-controls">
            <button id="testAudioBtn" class="btn-control btn-primary-control" onclick="testAudio()">
                🔊 Testar Som
            </button>
            <button id="audioBtn" class="btn-control" onclick="toggleAudio()">
                🔊 Som Ativo
            </button>
            <button class="btn-control" onclick="toggleFullscreen()">
                📺 Tela Cheia
            </button>
            <div id="clock" class="clock">00:00:00</div>
        </div>
    </header>

    <main>
        <!-- Chamada Atual -->
        <div class="current-call-section" id="panelBody">
            <div class="current-header">
                <div class="current-title">Chamada mais recente</div>
                <div id="currentBadge" style="display:none;"></div>
            </div>
            
            <div class="current-number-wrapper">
                <div id="currentNumber" class="current-number">---</div>
            </div>
            
            <div class="current-info-footer">
                <div id="currentName" class="current-name">Nenhum atendimento ativo</div>
                
                <div id="currentDestWrapper" style="display:none;">
                    <div id="currentDest" class="current-dest-card">
                        ---
                    </div>
                </div>

                <div id="currentOperator" class="current-operator" style="display:none;">
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/>
                        <circle cx="12" cy="7" r="4"/>
                    </svg>
                    <span id="currentOperatorText">Atendente: ---</span>
                </div>
            </div>
        </div>

        <!-- Histórico de Chamadas -->
        <div class="history-section">
            <div class="history-title">
                Chamadas Anteriores
                <span style="font-size: 13px; color: var(--text-secondary); font-weight: normal;">Últimas 5</span>
            </div>
            <div class="history-list" id="historyList">
                <div class="no-call">
                    <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
                        <circle cx="12" cy="12" r="10"/>
                        <line x1="12" y1="8" x2="12" y2="12"/>
                        <line x1="12" y1="16" x2="12.01" y2="16"/>
                    </svg>
                    <span>Nenhuma senha chamada ainda.</span>
                </div>
            </div>
        </div>
    </main>

    <footer>
        Painel Web Local • Conectado à central de senhas de atendimento do aplicativo
    </footer>

    <script>
        let lastCalledId = null;
        let isAudioEnabled = true;

        // Clock Update
        function updateClock() {
            const now = new Date();
            document.getElementById('clock').textContent = now.toLocaleTimeString('pt-BR');
        }
        setInterval(updateClock, 1000);
        updateClock();

        function toggleAudio() {
            isAudioEnabled = !isAudioEnabled;
            const btn = document.getElementById('audioBtn');
            if (isAudioEnabled) {
                btn.style.color = "var(--text)";
                btn.innerHTML = "🔊 Som Ativo";
            } else {
                btn.style.color = "var(--accent)";
                btn.innerHTML = "🔇 Som Mudo";
            }
        }

        // Play Beep Sound using browser synthesis
        function playChime() {
            if (!isAudioEnabled) return;
            try {
                const audioCtx = new (window.AudioContext || window.webkitAudioContext)();
                
                // Beep 1
                const osc1 = audioCtx.createOscillator();
                const gain1 = audioCtx.createGain();
                osc1.type = 'sine';
                osc1.frequency.setValueAtTime(554.37, audioCtx.currentTime); // C#5
                gain1.gain.setValueAtTime(0.12, audioCtx.currentTime);
                gain1.gain.exponentialRampToValueAtTime(0.01, audioCtx.currentTime + 0.35);
                osc1.connect(gain1);
                gain1.connect(audioCtx.destination);
                osc1.start();
                osc1.stop(audioCtx.currentTime + 0.35);

                // Beep 2 (delayed)
                setTimeout(() => {
                    const osc2 = audioCtx.createOscillator();
                    const gain2 = audioCtx.createGain();
                    osc2.type = 'sine';
                    osc2.frequency.setValueAtTime(880, audioCtx.currentTime); // A5
                    gain2.gain.setValueAtTime(0.12, audioCtx.currentTime);
                    gain2.gain.exponentialRampToValueAtTime(0.01, audioCtx.currentTime + 0.45);
                    osc2.connect(gain2);
                    gain2.connect(audioCtx.destination);
                    osc2.start();
                    osc2.stop(audioCtx.currentTime + 0.45);
                }, 180);

            } catch (e) {
                console.error("Audio error", e);
            }
        }

        // Test Audio Synthesis manually
        function testAudio() {
            playChime();
            setTimeout(() => {
                try {
                    const utterance = new SpeechSynthesisUtterance("Som verificado com sucesso. Painel pronto para chamadas.");
                    utterance.lang = 'pt-BR';
                    utterance.rate = 1.0;
                    window.speechSynthesis.speak(utterance);
                } catch (e) {
                    console.error("TTS error", e);
                }
            }, 500);
        }

        // Read Ticket aloud
        function speakTicket(number, name, dest) {
            if (!isAudioEnabled) return;
            setTimeout(() => {
                try {
                    // Spell out individual numbers for readability, but keep letters grouped.
                    // E.g. "P025" -> P, zero, dois, cinco
                    const digits = number.split('').map(char => {
                        if (isNaN(parseInt(char))) return char;
                        return char;
                    }).join(' ');

                    const text = `Senha ${'$'}{digits}, ${'$'}{name}, dirija-se ao ${'$'}{dest}`;
                    const utterance = new SpeechSynthesisUtterance(text);
                    utterance.lang = 'pt-BR';
                    utterance.rate = 0.95;
                    utterance.pitch = 1.05;
                    window.speechSynthesis.speak(utterance);
                } catch (e) {
                    console.error("TTS error", e);
                }
            }, 600);
        }

        // Fullscreen Toggle
        function toggleFullscreen() {
            if (!document.fullscreenElement) {
                document.documentElement.requestFullscreen().catch(err => {
                    console.error(`Error attempting to enable full-screen: ${'$'}{err.message}`);
                });
            } else {
                document.exitFullscreen();
            }
        }

        // Fetch data from Android Local Server
        async function fetchTickets() {
            try {
                const response = await fetch('/api/tickets');
                const tickets = await response.json();

                // Hide connection lost banner
                document.getElementById('connBanner').style.display = 'none';

                // Find Called (Calling)
                const calledTickets = tickets
                    .filter(t => t.status === "Chamado")
                    .sort((a, b) => b.id_senha.localeCompare(a.id_senha));

                if (calledTickets.length > 0) {
                    const latest = calledTickets[0];
                    const panel = document.getElementById('panelBody');
                    panel.classList.add('has-call');

                    // If this is a new call, flash and sound
                    if (lastCalledId !== latest.id_senha) {
                        lastCalledId = latest.id_senha;
                        playChime();
                        speakTicket(latest.id_senha, latest.nome, latest.destino || 'atendimento');
                        
                        // Flash panel
                        panel.classList.remove('flash-active');
                        void panel.offsetWidth; // Trigger reflow
                        panel.classList.add('flash-active');
                    }

                    document.getElementById('currentNumber').textContent = latest.id_senha;
                    document.getElementById('currentName').textContent = latest.nome;
                    
                    // Destination layout
                    const destWrapper = document.getElementById('currentDestWrapper');
                    if (latest.destino) {
                        document.getElementById('currentDest').textContent = latest.destino;
                        destWrapper.style.display = 'block';
                    } else {
                        destWrapper.style.display = 'none';
                    }

                    // Operator
                    const operatorEl = document.getElementById('currentOperator');
                    if (latest.operador) {
                        document.getElementById('currentOperatorText').textContent = "Atendente: " + latest.operador;
                        operatorEl.style.display = 'flex';
                    } else {
                        operatorEl.style.display = 'none';
                    }

                    // Badge priority detection
                    const badge = document.getElementById('currentBadge');
                    const isPriority = latest.id_senha.toUpperCase().startsWith('P') || latest.nome.toUpperCase().includes('PREF');
                    badge.style.display = 'inline-flex';
                    if (isPriority) {
                        badge.className = "badge badge-priority";
                        badge.innerHTML = "⭐ Atendimento Preferencial";
                    } else {
                        badge.className = "badge badge-normal";
                        badge.innerHTML = "Atendimento Normal";
                    }

                } else {
                    const panel = document.getElementById('panelBody');
                    panel.classList.remove('has-call');
                    document.getElementById('currentNumber').textContent = "---";
                    document.getElementById('currentName').textContent = "Nenhum atendimento ativo";
                    document.getElementById('currentDestWrapper').style.display = 'none';
                    document.getElementById('currentOperator').style.display = 'none';
                    document.getElementById('currentBadge').style.display = 'none';
                }

                // Render History List (last 5 completed or called items, newest first)
                const historyList = document.getElementById('historyList');
                const historyItems = tickets
                    .filter(t => t.status === "Atendido" || t.status === "Chamado")
                    .slice(-5)
                    .reverse();
                
                if (historyItems.length === 0) {
                    historyList.innerHTML = `
                        <div class="no-call">
                            <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
                                <circle cx="12" cy="12" r="10"/>
                                <line x1="12" y1="8" x2="12" y2="12"/>
                                <line x1="12" y1="16" x2="12.01" y2="16"/>
                            </svg>
                            <span>Nenhuma senha chamada ainda.</span>
                        </div>
                    `;
                } else {
                    historyList.innerHTML = '';
                    historyItems.forEach(ticket => {
                        const isPriority = ticket.id_senha.toUpperCase().startsWith('P');
                        const badgeHtml = isPriority 
                            ? `<span class="badge badge-priority history-badge">PREF</span>`
                            : `<span class="badge badge-normal history-badge">NORMAL</span>`;

                        const div = document.createElement('div');
                        div.className = 'history-item';
                        div.innerHTML = `
                            <div class="history-info">
                                <div class="history-number-row">
                                    <span class="history-number">${'$'}{ticket.id_senha}</span>
                                    ${'$'}{badgeHtml}
                                </div>
                                <span class="history-name">${'$'}{ticket.nome}</span>
                            </div>
                            <span class="history-dest">${'$'}{ticket.destino || 'ATENDIMENTO'}</span>
                        `;
                        historyList.appendChild(div);
                    });
                }

            } catch (error) {
                console.error("Error fetching tickets", error);
                document.getElementById('connBanner').style.display = 'block';
            }
        }

        // Start Polling every 1.5 seconds
        setInterval(fetchTickets, 1500);
        fetchTickets();
    </script>
</body>
</html>
        """.trimIndent()
    }
}
