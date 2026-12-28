package cn.jailedbird.arouter_gradle_plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

class RouteScannerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun scansRouteClassesFromDirectoriesAndJars() {
        val classesDir = temporaryFolder.newFolder("classes")
        val routesDir = File(classesDir, "com/alibaba/android/arouter/routes")
        routesDir.mkdirs()
        File(classesDir, ARouterNames.LOGISTICS_CENTER_FILE).apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(0))
        }

        val rootClass = "com/alibaba/android/arouter/routes/ARouter\$\$Root\$\$app"
        val providerClass = "com/alibaba/android/arouter/routes/ARouter\$\$Providers\$\$lib"
        val interceptorClass = "com/alibaba/android/arouter/routes/ARouter\$\$Interceptors\$\$lib"
        writeClass(File(routesDir, "ARouter\$\$Root\$\$app.class"), classBytes(rootClass, ARouterNames.I_ROUTE_ROOT))
        // Not under the routes package and therefore intentionally ignored.
        writeClass(File(classesDir, "com/example/OutsideRoute.class"), classBytes("com/example/OutsideRoute", ARouterNames.I_ROUTE_ROOT))

        val dependencyJar = temporaryFolder.newFile("dependency.jar")
        JarOutputStream(dependencyJar.outputStream()).use { output ->
            addEntry(output, "$providerClass.class", classBytes(providerClass, ARouterNames.I_PROVIDER_GROUP))
            addEntry(output, "$interceptorClass.class", classBytes(interceptorClass, ARouterNames.I_INTERCEPTOR_GROUP))
            // Duplicate route classes must be de-duplicated regardless of their source.
            addEntry(output, "$rootClass.class", classBytes(rootClass, ARouterNames.I_ROUTE_ROOT))
            addEntry(output, "$rootClass\$\$unrelated.class", classBytes("$rootClass\$\$unrelated", "java/lang/Runnable"))
            addEntry(output, ARouterNames.LOGISTICS_CENTER_FILE, ByteArray(0))
        }

        val index = RouteScanner.scan(
            jars = listOf(dependencyJar),
            directories = listOf(classesDir),
        )

        assertEquals(listOf(rootClass), index.roots)
        assertEquals(listOf(interceptorClass), index.interceptors)
        assertEquals(listOf(providerClass), index.providers)
        assertTrue(index.hasLogisticsCenter)
        assertEquals(3, index.routeCount)
    }

    @Test
    fun reportsMissingLogisticsCenterAndIgnoresAbstractOrInterfaceClasses() {
        val classesDir = temporaryFolder.newFolder("empty-classes")
        val routesDir = File(classesDir, "com/alibaba/android/arouter/routes")
        routesDir.mkdirs()
        writeClass(
            File(routesDir, "AbstractRoot.class"),
            classBytes("com/alibaba/android/arouter/routes/AbstractRoot", ARouterNames.I_ROUTE_ROOT, Opcodes.ACC_ABSTRACT),
        )

        val index = RouteScanner.scan(jars = emptyList(), directories = listOf(classesDir))

        assertFalse(index.hasLogisticsCenter)
        assertTrue(index.roots.isEmpty())
    }

    private fun writeClass(file: File, bytes: ByteArray) {
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }

    private fun addEntry(output: JarOutputStream, name: String, bytes: ByteArray) {
        output.putNextEntry(JarEntry(name))
        output.write(bytes)
        output.closeEntry()
    }

    private fun classBytes(
        internalName: String,
        interfaceName: String,
        access: Int = Opcodes.ACC_PUBLIC,
    ): ByteArray {
        val writer = ClassWriter(0)
        writer.visit(Opcodes.V1_8, access, internalName, null, "java/lang/Object", arrayOf(interfaceName))
        writer.visitEnd()
        return writer.toByteArray()
    }
}
