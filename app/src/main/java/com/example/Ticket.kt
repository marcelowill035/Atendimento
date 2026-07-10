package com.example

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class Ticket(
    @Json(name = "id_senha") val id_senha: String,
    @Json(name = "nome") val nome: String,
    @Json(name = "horario_entrada") val horario_entrada: String,
    @Json(name = "status") val status: String, // "Aguardando", "Chamado", "Atendido", "Cancelado"
    @Json(name = "destino") val destino: String? = null,
    @Json(name = "operador") val operador: String? = null,
    @Json(name = "created_at") val created_at: String? = null
)
