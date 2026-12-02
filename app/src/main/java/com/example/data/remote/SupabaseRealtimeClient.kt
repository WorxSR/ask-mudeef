package com.example.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseRealtimeClient(
    private val scope: CoroutineScope,
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var refCounter = 1

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _changeSignals = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val changeSignals: SharedFlow<String> = _changeSignals.asSharedFlow()

    fun connect(credentials: SupabaseCredentials) {
        if (!credentials.isConfigured) return
        disconnect()

        val wsBase = credentials.normalizedBaseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val wsUrl = "${wsBase}realtime/v1/websocket?apikey=${credentials.anonKey}&vsn=1.0.0"

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _isConnected.value = true
                    joinPublicChanges(webSocket)
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.contains("postgres_changes")) {
                        _changeSignals.tryEmit(text)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _isConnected.value = false
                    heartbeatJob?.cancel()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _isConnected.value = false
                    heartbeatJob?.cancel()
                }
            },
        )
    }

    fun disconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "Client closed")
        webSocket = null
        _isConnected.value = false
    }

    private fun joinPublicChanges(ws: WebSocket) {
        val ref = (refCounter++).toString()
        val changesArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("event", "*")
                    put("schema", "public")
                },
            )
        }
        val payload = JSONObject().apply {
            put("config", JSONObject().apply {
                put("postgres_changes", changesArray)
            })
        }
        val joinFrame = JSONArray().apply {
            put(ref)
            put(ref)
            put("realtime:public")
            put("phx_join")
            put(payload)
        }
        ws.send(joinFrame.toString())
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(25_000)
                val ref = (refCounter++).toString()
                val hb = """[null,"$ref","phoenix","heartbeat",{}]"""
                ws.send(hb)
            }
        }
    }
}
