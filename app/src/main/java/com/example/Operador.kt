package com.example

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class Operador(
    @Json(name = "id") val id: String,
    @Json(name = "atendedor") val atendedor: String,
    @Json(name = "foto") val foto: String, // URL/Base64/Preset indicator
    @Json(name = "status") val status: String // "Ativo" or "Inativo"
)
