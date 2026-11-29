package com.munserv.wards.domain

import com.munserv.shared.types.PodId
import com.munserv.shared.types.WardId

/**
 * An optional grouping of sectors inside a pod (`domain/ward.md`).
 */
data class Ward(
    val id: WardId,
    val podId: PodId,
    val name: String,
)
