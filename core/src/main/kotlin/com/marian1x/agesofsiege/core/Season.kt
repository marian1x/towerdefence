package com.marian1x.agesofsiege.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Opt-in economy prototype carried by the existing authenticated game connection. */
@Serializable
@SerialName("seasonRead")
data object SeasonRead : NetMsg()

@Serializable
@SerialName("seasonUpgrade")
data class SeasonUpgrade(val seasonId: String, val expectedLevel: Int, val requestId: String) : NetMsg()

@Serializable
@SerialName("seasonCity")
data class SeasonCity(
    val seasonId: String,
    val level: Int,
    val resources: Cost,
    val perMinute: Cost,
    val storageCap: Int,
    val upgradeCost: Cost?,
    val upgradeRemainingMs: Long,
    val upgradeDurationMs: Long,
    val requestId: String? = null,
    val error: String? = null,
) : NetMsg()

@Serializable
@SerialName("seasonUnavailable")
data class SeasonUnavailable(val requestId: String?, val reason: String) : NetMsg()
