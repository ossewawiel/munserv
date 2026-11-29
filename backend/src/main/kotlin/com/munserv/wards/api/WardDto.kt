package com.munserv.wards.api

import com.munserv.wards.domain.Ward
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "A ward of the pod")
data class PodWardResponse(
    @field:Schema(description = "Ward id", example = "550e8400-e29b-41d4-a716-446655440030", format = "uuid")
    val id: String,
    @field:Schema(description = "Ward name", example = "Test Ward North")
    val name: String,
)

@Schema(description = "The pod's wards, ordered by name")
data class PodWardListResponse(
    @field:Schema(description = "Wards ordered by name; empty for a pod without wards")
    val items: List<PodWardResponse>,
)

fun Ward.toResponse(): PodWardResponse = PodWardResponse(id = id.value.toString(), name = name)

fun List<Ward>.toListResponse(): PodWardListResponse = PodWardListResponse(items = map { it.toResponse() })
