package com.taksolutions.uasready.ui.presentation

import org.json.JSONException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** A short, user-facing reason a live fetch failed, e.g. "timed out". Walks the cause chain. */
object FetchFailureText {

    fun reason(error: Throwable?): String? {
        if (error == null) return null
        var e: Throwable? = error
        val seen = mutableSetOf<Throwable>()
        while (e != null && seen.add(e)) {
            when (e) {
                is UnknownHostException -> return "no connection"
                is ConnectException, is NoRouteToHostException -> return "can't connect"
                is SSLException -> return "secure connection failed"
                is InterruptedIOException -> return "timed out" // SocketTimeoutException and OkHttp call timeouts
                is JSONException -> return "unexpected response"
            }
            if (e.message?.contains("HTTP", ignoreCase = false) == true) {
                return Regex("HTTP (?:Error: )?(\\d{3})").find(e.message!!)?.let { "server error ${it.groupValues[1]}" } ?: "server error"
            }
            e = e.cause
        }
        return "failed"
    }
}
