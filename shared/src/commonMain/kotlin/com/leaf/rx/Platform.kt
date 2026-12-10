package com.leaf.rx

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
