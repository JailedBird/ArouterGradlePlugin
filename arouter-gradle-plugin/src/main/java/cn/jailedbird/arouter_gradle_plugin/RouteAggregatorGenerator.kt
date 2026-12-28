package cn.jailedbird.arouter_gradle_plugin

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import java.io.File

/**
 * Generates a single, very small implementation of each ARouter group
 * interface. Each generated class delegates to every discovered route class.
 */
internal object RouteAggregatorGenerator {

    fun generate(index: RouteIndex, outputDirectory: File) {
        outputDirectory.mkdirs()
        RouteKind.entries.forEach { kind ->
            val bytes = generateAggregator(kind, index.classesFor(kind))
            val output = File(outputDirectory, "${kind.aggregatorInternalName}.class")
            output.parentFile.mkdirs()
            output.writeBytes(bytes)
        }
    }

    fun generateAggregator(kind: RouteKind, routeClasses: List<String>): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC or Opcodes.ACC_FINAL or Opcodes.ACC_SUPER,
            kind.aggregatorInternalName,
            null,
            "java/lang/Object",
            arrayOf(kind.interfaceInternalName),
        )

        writer.visitMethod(
            Opcodes.ACC_PUBLIC,
            "<init>",
            "()V",
            null,
            null,
        ).apply {
            visitCode()
            visitVarInsn(Opcodes.ALOAD, 0)
            visitMethodInsn(
                Opcodes.INVOKESPECIAL,
                "java/lang/Object",
                "<init>",
                "()V",
                false,
            )
            visitInsn(Opcodes.RETURN)
            visitMaxs(1, 1)
            visitEnd()
        }

        writer.visitMethod(
            Opcodes.ACC_PUBLIC,
            ARouterNames.LOAD_INTO,
            ARouterNames.LOAD_INTO_DESCRIPTOR,
            null,
            null,
        ).apply {
            visitCode()
            routeClasses.forEach { routeClass ->
                visitTypeInsn(Opcodes.NEW, routeClass)
                visitInsn(Opcodes.DUP)
                visitMethodInsn(
                    Opcodes.INVOKESPECIAL,
                    routeClass,
                    "<init>",
                    "()V",
                    false,
                )
                visitVarInsn(Opcodes.ALOAD, 1)
                visitMethodInsn(
                    Opcodes.INVOKEVIRTUAL,
                    routeClass,
                    ARouterNames.LOAD_INTO,
                    ARouterNames.LOAD_INTO_DESCRIPTOR,
                    false,
                )
            }
            visitInsn(Opcodes.RETURN)
            visitMaxs(0, 0)
            visitEnd()
        }

        writer.visitEnd()
        return writer.toByteArray()
    }
}
