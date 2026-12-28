package cn.jailedbird.arouter_gradle_plugin

import org.gradle.api.GradleException
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import java.io.File
import java.io.InputStream
import java.util.jar.JarFile

/**
 * Reads only the compiled classes that can contain ARouter generated route
 * metadata. No class or resource is copied to the output.
 */
internal object RouteScanner {

    fun scan(jars: Iterable<File>, directories: Iterable<File>): RouteIndex {
        val roots = sortedSetOf<String>()
        val interceptors = sortedSetOf<String>()
        val providers = sortedSetOf<String>()
        var hasLogisticsCenter = false

        directories.forEach { directory ->
            if (File(directory, ARouterNames.LOGISTICS_CENTER_FILE).isFile) {
                hasLogisticsCenter = true
            }

            val routesDirectory = File(directory, ARouterNames.ROUTER_PACKAGE)
            if (routesDirectory.isDirectory) {
                routesDirectory.walkTopDown()
                    .filter { it.isFile && it.name.endsWith(".class") }
                    .forEach { file ->
                        file.inputStream().use { input ->
                            scanClass(input, file.absolutePath, roots, interceptors, providers)
                        }
                    }
            }
        }

        jars.forEach { jarFile ->
            if (!jarFile.isFile) return@forEach
            JarFile(jarFile).use { jar ->
                val entries = jar.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue

                    when {
                        entry.name == ARouterNames.LOGISTICS_CENTER_FILE -> {
                            hasLogisticsCenter = true
                        }

                        entry.name.startsWith(ARouterNames.ROUTER_PACKAGE) &&
                            entry.name.endsWith(".class") -> {
                            jar.getInputStream(entry).use { input ->
                                scanClass(
                                    input,
                                    "${jarFile.name}!/${entry.name}",
                                    roots,
                                    interceptors,
                                    providers,
                                )
                            }
                        }
                    }
                }
            }
        }

        return RouteIndex(
            roots = roots.toList(),
            interceptors = interceptors.toList(),
            providers = providers.toList(),
            hasLogisticsCenter = hasLogisticsCenter,
        )
    }

    private fun scanClass(
        input: InputStream,
        source: String,
        roots: MutableSet<String>,
        interceptors: MutableSet<String>,
        providers: MutableSet<String>,
    ) {
        try {
            val reader = ClassReader(input)
            var access = 0
            var name: String? = null
            val interfaces = mutableSetOf<String>()

            reader.accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visit(
                        version: Int,
                        classAccess: Int,
                        className: String?,
                        signature: String?,
                        superName: String?,
                        classInterfaces: Array<String>?,
                    ) {
                        access = classAccess
                        name = className
                        classInterfaces?.let { interfaces.addAll(it) }
                    }
                },
                ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES,
            )

            if (name == null ||
                access and (Opcodes.ACC_INTERFACE or Opcodes.ACC_ABSTRACT) != 0
            ) {
                return
            }

            val target = when {
                ARouterNames.I_ROUTE_ROOT in interfaces -> roots
                ARouterNames.I_INTERCEPTOR_GROUP in interfaces -> interceptors
                ARouterNames.I_PROVIDER_GROUP in interfaces -> providers
                else -> return
            }
            target += name!!
        } catch (e: Exception) {
            throw GradleException("Failed to scan ARouter route class from $source", e)
        }
    }
}
