package com.ineedmypills.zenith.domain.model

import kotlinx.serialization.Serializable

@Serializable
public data class HomeDataResult(val trending: List<Anime>, val seasonal: List<Anime>,)
