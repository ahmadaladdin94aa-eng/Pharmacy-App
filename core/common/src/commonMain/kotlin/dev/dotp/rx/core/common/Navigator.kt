package dev.dotp.rx.core.common

interface Route

interface Navigator {
    fun goTo(route: Route)
    fun back(): Boolean
    fun replaceRoot(route: Route)
}
