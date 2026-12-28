package cn.jailedbird.arouter_gradle_plugin

internal data class RouteIndex(
    val roots: List<String>,
    val interceptors: List<String>,
    val providers: List<String>,
    val hasLogisticsCenter: Boolean,
) {
    fun classesFor(kind: RouteKind): List<String> = when (kind) {
        RouteKind.ROOT -> roots
        RouteKind.INTERCEPTOR -> interceptors
        RouteKind.PROVIDER -> providers
    }

    val routeCount: Int
        get() = roots.size + interceptors.size + providers.size
}
