package dev.dotp.rx

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
