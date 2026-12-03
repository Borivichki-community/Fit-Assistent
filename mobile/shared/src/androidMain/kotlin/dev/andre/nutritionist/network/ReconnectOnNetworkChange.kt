package dev.andre.nutritionist.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import io.grpc.ManagedChannel

/**
 * Когда телефон переходит на другую сеть, прежнее соединение с сервером ещё считается открытым, но ответов по нему
 * не будет. Канал переводится в покой, и следующий запрос открывает новое соединение.
 */
fun reconnectOnNetworkChange(context: Context, channel: ManagedChannel) {
    val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return
    val callback = object : ConnectivityManager.NetworkCallback() {
        private var current: Network? = null // mutable by design: запоминается последняя сеть по умолчанию

        override fun onAvailable(network: Network) {
            val previous = current
            current = network
            if (previous != null && previous != network) channel.enterIdle()
        }
    }
    runCatching { manager.registerDefaultNetworkCallback(callback) }
}
