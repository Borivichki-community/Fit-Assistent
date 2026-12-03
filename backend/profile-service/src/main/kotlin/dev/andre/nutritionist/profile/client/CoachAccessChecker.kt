package dev.andre.nutritionist.profile.client

import dev.andre.nutritionist.profile.grpc.security.AuthContext

/** Спрашивает у владельца связей «тренер — клиент», разрешён ли тренеру просмотр данных клиента. */
fun interface CoachAccessChecker {
    /** true только для действующей связи, в которой клиент разрешил смотреть дневник. */
    suspend fun canViewClientData(
        coach: AuthContext,
        clientId: String,
    ): Boolean
}
