package cn.jailedbird.arouter_gradle_plugin

internal enum class RouteKind(
    val interfaceInternalName: String,
    val aggregatorInternalName: String,
    val registerMethodName: String,
    val registerDescriptor: String,
) {
    ROOT(
        ARouterNames.I_ROUTE_ROOT,
        ARouterNames.ROOT_AGGREGATOR,
        ARouterNames.REGISTER_ROUTE_ROOT,
        "(L${ARouterNames.I_ROUTE_ROOT};)V",
    ),
    INTERCEPTOR(
        ARouterNames.I_INTERCEPTOR_GROUP,
        ARouterNames.INTERCEPTOR_AGGREGATOR,
        ARouterNames.REGISTER_INTERCEPTOR,
        "(L${ARouterNames.I_INTERCEPTOR_GROUP};)V",
    ),
    PROVIDER(
        ARouterNames.I_PROVIDER_GROUP,
        ARouterNames.PROVIDER_AGGREGATOR,
        ARouterNames.REGISTER_PROVIDER,
        "(L${ARouterNames.I_PROVIDER_GROUP};)V",
    ),
}
