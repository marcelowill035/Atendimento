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
            jsonBuilder.append(
                """{
                "id_senha": "${ticket.id_senha}",
                "nome": "${ticket.nome}",
                "horario_entrada": "${ticket.horario_entrada}",
                "status": "${ticket.status}",
                "destino": $destStr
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
            --primary-dark: #4f46e5;
            --background: #0f172a;
            --surface: #1e293b;
            --text: #f8fafc;
            --text-secondary: #94a3b8;
            --success: #22c55e;
            --accent: #f43f5e;
            --card-border: #334155;
        }

        * {
            box-sizing: border-box;
            margin: 0;
            padding: 0;
            font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif;
        }

        body {
            background-color: var(--background);
            color: var(--text);
            min-height: 100vh;
            display: flex;
            flex-direction: column;
            overflow: hidden;
        }

        header {
            background-color: var(--surface);
            padding: 20px 40px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            border-bottom: 2px solid var(--card-border);
            box-shadow: 0 4px 6px -1px rgb(0 0 0 / 0.1);
        }

        .logo {
            font-size: 28px;
            font-weight: 800;
            color: var(--primary);
            display: flex;
            align-items: center;
            gap: 10px;
            letter-spacing: 1px;
        }

        .clock {
            font-size: 24px;
            font-weight: 600;
            color: var(--text-secondary);
        }

        main {
            flex: 1;
            display: grid;
            grid-template-columns: 1.6fr 1fr;
            gap: 30px;
            padding: 30px 40px;
            height: calc(100vh - 85px);
        }

        .current-call-section {
            background-color: var(--surface);
            border-radius: 24px;
            border: 2px solid var(--card-border);
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            padding: 40px;
            position: relative;
            overflow: hidden;
            box-shadow: 0 10px 15px -3px rgb(0 0 0 / 0.3);
        }

        .current-call-section::before {
            content: '';
            position: absolute;
            top: 0;
            left: 0;
            width: 100%;
            height: 10px;
            background: linear-gradient(90deg, var(--primary), var(--accent));
        }

        .current-title {
            font-size: 24px;
            color: var(--text-secondary);
            text-transform: uppercase;
            font-weight: 700;
            letter-spacing: 4px;
            margin-bottom: 10px;
        }

        .current-number {
            font-size: clamp(80px, 15vw, 180px);
            font-weight: 900;
            color: var(--accent);
            text-shadow: 0 0 40px rgba(244, 63, 94, 0.2);
            line-height: 1.1;
            margin: 10px 0;
            animation: pulse 2s infinite alternate;
        }

        .current-name {
            font-size: 32px;
            font-weight: 600;
            color: var(--text);
            margin-bottom: 20px;
            text-align: center;
            max-width: 90%;
            white-space: nowrap;
            overflow: hidden;
            text-overflow: ellipsis;
        }

        .current-dest {
            background-color: rgba(99, 102, 241, 0.15);
            border: 2px solid var(--primary);
            color: var(--text);
            padding: 16px 48px;
            border-radius: 50px;
            font-size: 38px;
            font-weight: 800;
            letter-spacing: 2px;
            box-shadow: 0 0 30px rgba(99, 102, 241, 0.2);
        }

        .history-section {
            background-color: var(--surface);
            border-radius: 24px;
            border: 2px solid var(--card-border);
            padding: 30px;
            display: flex;
            flex-direction: column;
            box-shadow: 0 10px 15px -3px rgb(0 0 0 / 0.3);
        }

        .history-title {
            font-size: 22px;
            font-weight: 700;
            color: var(--text);
            margin-bottom: 20px;
            padding-bottom: 10px;
            border-bottom: 2px solid var(--card-border);
            display: flex;
            justify-content: space-between;
            align-items: center;
        }

        .history-list {
            flex: 1;
            display: flex;
            flex-direction: column;
            gap: 15px;
            overflow-y: auto;
        }

        .history-item {
            background-color: rgba(15, 23, 42, 0.5);
            border: 1px solid var(--card-border);
            border-radius: 16px;
            padding: 16px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            transition: all 0.3s ease;
        }

        .history-item:hover {
            border-color: var(--primary);
            transform: translateX(-5px);
        }

        .history-info {
            display: flex;
            flex-direction: column;
            gap: 4px;
        }

        .history-number {
            font-size: 24px;
            font-weight: 800;
            color: var(--primary);
        }

        .history-name {
            font-size: 16px;
            color: var(--text-secondary);
            font-weight: 500;
        }

        .history-dest {
            font-size: 20px;
            font-weight: 700;
            color: var(--success);
            background-color: rgba(34, 197, 94, 0.1);
            padding: 8px 16px;
            border-radius: 12px;
            border: 1px solid rgba(34, 197, 94, 0.2);
        }

        .no-call {
            font-size: 24px;
            color: var(--text-secondary);
            text-align: center;
            margin-top: 40px;
        }

        .audio-toggle {
            background: none;
            border: 1px solid var(--text-secondary);
            color: var(--text-secondary);
            padding: 6px 12px;
            border-radius: 8px;
            cursor: pointer;
            font-size: 13px;
            display: flex;
            align-items: center;
            gap: 6px;
            transition: all 0.2s ease;
        }

        .audio-toggle:hover {
            border-color: var(--text);
            color: var(--text);
        }

        .audio-active {
            background-color: rgba(99, 102, 241, 0.2);
            border-color: var(--primary);
            color: var(--text);
        }

        @keyframes pulse {
            from {
                transform: scale(0.98);
            }
            to {
                transform: scale(1.02);
            }
        }

        /* Flash screen effect when calling */
        .flash-active {
            animation: flashBg 0.5s ease 4;
        }

        @keyframes flashBg {
            0%, 100% { background-color: var(--surface); }
            50% { background-color: rgba(99, 102, 241, 0.4); }
        }
    </style>
</head>
<body>

    <header>
        <div class="logo">
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
                <path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/>
                <line x1="12" y1="9" x2="12" y2="13"/>
                <line x1="12" y1="17" x2="12.01" y2="17"/>
            </svg>
            PAINEL WEB DE CHAMADA
        </div>
        <div style="display: flex; gap: 15px; align-items: center;">
            <button id="audioBtn" class="audio-toggle audio-active" onclick="toggleAudio()">
                🔊 Som Ativo
            </button>
            <div id="clock" class="clock">18:00:00</div>
        </div>
    </header>

    <main>
        <!-- Chamada Atual -->
        <div class="current-call-section" id="panelBody">
            <div class="current-title">Chamada Recente</div>
            <div id="currentNumber" class="current-number">---</div>
            <div id="currentName" class="current-name">Nenhum atendimento ativo</div>
            <div id="currentDest" class="current-dest">---</div>
        </div>

        <!-- Histórico de Chamadas -->
        <div class="history-section">
            <div class="history-title">
                Chamadas Anteriores
            </div>
            <div class="history-list" id="historyList">
                <div class="no-call">Nenhuma senha chamada ainda.</div>
            </div>
        </div>
    </main>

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
                btn.className = "audio-toggle audio-active";
                btn.textContent = "🔊 Som Ativo";
            } else {
                btn.className = "audio-toggle";
                btn.textContent = "🔇 Mudo";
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
                osc1.frequency.setValueAtTime(587.33, audioCtx.currentTime); // D5
                gain1.gain.setValueAtTime(0.1, audioCtx.currentTime);
                gain1.gain.exponentialRampToValueAtTime(0.01, audioCtx.currentTime + 0.3);
                osc1.connect(gain1);
                gain1.connect(audioCtx.destination);
                osc1.start();
                osc1.stop(audioCtx.currentTime + 0.3);

                // Beep 2 (delayed)
                setTimeout(() => {
                    const osc2 = audioCtx.createOscillator();
                    const gain2 = audioCtx.createGain();
                    osc2.type = 'sine';
                    osc2.frequency.setValueAtTime(880, audioCtx.currentTime); // A5
                    gain2.gain.setValueAtTime(0.1, audioCtx.currentTime);
                    gain2.gain.exponentialRampToValueAtTime(0.01, audioCtx.currentTime + 0.4);
                    osc2.connect(gain2);
                    gain2.connect(audioCtx.destination);
                    osc2.start();
                    osc2.stop(audioCtx.currentTime + 0.4);
                }, 150);

            } catch (e) {
                console.error("Audio error", e);
            }
        }

        // Read Ticket aloud
        fun_speak = function(number, name, dest) {
            if (!isAudioEnabled) return;
            setTimeout(() => {
                try {
                    const text = `Senha ${'$'}{number.split('').join(' ')}, ${'$'}{name}, dirija-se ao ${'$'}{dest}`;
                    const utterance = new SpeechSynthesisUtterance(text);
                    utterance.lang = 'pt-BR';
                    utterance.rate = 1.0;
                    utterance.pitch = 1.0;
                    window.speechSynthesis.speak(utterance);
                } catch (e) {
                    console.error("TTS error", e);
                }
            }, 600);
        }

        // Fetch data from Android Local Server
        async function fetchTickets() {
            try {
                const response = await fetch('/api/tickets');
                const tickets = await response.json();

                // Find Chamados (Calling)
                const calledTickets = tickets
                    .filter(t => t.status === "Chamado")
                    .sort((a, b) => b.id_senha.localeCompare(a.id_senha)); // Simple sort to find latest

                const finishedOrOthers = tickets
                    .filter(t => t.status === "Atendido" || t.status === "Chamado")
                    .reverse(); // Reverse list to get history

                if (calledTickets.length > 0) {
                    const latest = calledTickets[0];
                    
                    // If this is a new call, flash and sound
                    if (lastCalledId !== latest.id_senha) {
                        lastCalledId = latest.id_senha;
                        playChime();
                        fun_speak(latest.id_senha, latest.nome, latest.destino || 'atendimento');
                        
                        // Flash panel
                        const panel = document.getElementById('panelBody');
                        panel.classList.remove('flash-active');
                        void panel.offsetWidth; // Trigger reflow
                        panel.classList.add('flash-active');
                    }

                    document.getElementById('currentNumber').textContent = latest.id_senha;
                    document.getElementById('currentName').textContent = latest.nome;
                    document.getElementById('currentDest').textContent = latest.destino || '---';
                } else {
                    document.getElementById('currentNumber').textContent = "---";
                    document.getElementById('currentName').textContent = "Nenhum atendimento ativo";
                    document.getElementById('currentDest').textContent = "---";
                }

                // Render History List (excluding the very current called one, or showing all historic items)
                const historyList = document.getElementById('historyList');
                historyList.innerHTML = '';

                // Get all "Atendido" or "Chamado" tickets for history, max 5, skipping the current active one if desired
                const historyItems = tickets.filter(t => t.status === "Atendido" || t.status === "Chamado").slice(-5).reverse();
                
                if (historyItems.length === 0) {
                    historyList.innerHTML = '<div class="no-call">Nenhuma senha chamada ainda.</div>';
                } else {
                    historyItems.forEach(ticket => {
                        const div = document.createElement('div');
                        div.className = 'history-item';
                        div.innerHTML = `
                            <div class="history-info">
                                <span class="history-number">${'$'}{ticket.id_senha}</span>
                                <span class="history-name">${'$'}{ticket.nome}</span>
                            </div>
                            <span class="history-dest">${'$'}{ticket.destino || '---'}</span>
                        `;
                        historyList.appendChild(div);
                    });
                }

            } catch (error) {
                console.error("Error fetching tickets", error);
            }
        }

        // Start Polling
        setInterval(fetchTickets, 1500);
        fetchTickets();
    </script>
</body>
</html>
        """.trimIndent()
    }
}
