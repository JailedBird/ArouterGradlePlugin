package cn.jailedbird.arouter_gradle_plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.TypeInsnNode

class LogisticsCenterInstrumentationTest {

    @Test
    fun injectsAllAggregatorRegistrationCallsIntoLoadRouterMap() {
        val output = instrument(logisticsCenterBytes(withLoadRouterMap = true))
        val node = readClass(output)
        val loadRouterMap = node.methods.single { it.name == ARouterNames.LOAD_ROUTER_MAP }
        val instructions = loadRouterMap.instructions.toArray()

        RouteKind.entries.forEach { kind ->
            assertTrue(
                "missing generated aggregator instantiation for ${kind.name}",
                instructions.any {
                    it is TypeInsnNode &&
                        it.opcode == Opcodes.NEW &&
                        it.desc == kind.aggregatorInternalName
                }
            )
            assertTrue(
                "missing registration call for ${kind.name}",
                instructions.any {
                    it is MethodInsnNode &&
                        it.opcode == Opcodes.INVOKESTATIC &&
                        it.owner == ARouterNames.LOGISTICS_CENTER &&
                        it.name == kind.registerMethodName &&
                        it.desc == kind.registerDescriptor
                }
            )
        }

        // Re-running instrumentation over already instrumented bytes must not duplicate hooks.
        val twice = readClass(instrument(output))
        val registerCalls = twice.methods.single { it.name == ARouterNames.LOAD_ROUTER_MAP }
            .instructions.toArray()
            .filterIsInstance<MethodInsnNode>()
            .count { it.opcode == Opcodes.INVOKESTATIC && it.owner == ARouterNames.LOGISTICS_CENTER }
        assertEquals(RouteKind.entries.size, registerCalls)
    }

    @Test
    fun failsClearlyWhenTargetMethodIsMissing() {
        try {
            instrument(logisticsCenterBytes(withLoadRouterMap = false))
            fail("Expected instrumentation of an unsupported LogisticsCenter to fail")
        } catch (error: IllegalStateException) {
            assertTrue(error.message.orEmpty().contains(ARouterNames.LOAD_ROUTER_MAP))
        }
    }

    private fun instrument(bytes: ByteArray): ByteArray {
        val reader = ClassReader(bytes)
        val writer = ClassWriter(reader, ClassWriter.COMPUTE_MAXS)
        reader.accept(LogisticsCenterClassVisitor(Opcodes.ASM9, writer), 0)
        return writer.toByteArray()
    }

    private fun readClass(bytes: ByteArray): ClassNode {
        val node = ClassNode()
        ClassReader(bytes).accept(node, 0)
        return node
    }

    private fun logisticsCenterBytes(withLoadRouterMap: Boolean): ByteArray {
        val writer = ClassWriter(ClassWriter.COMPUTE_MAXS)
        writer.visit(
            Opcodes.V1_8,
            Opcodes.ACC_PUBLIC,
            ARouterNames.LOGISTICS_CENTER,
            null,
            "java/lang/Object",
            null,
        )
        writer.visitField(
            Opcodes.ACC_PRIVATE or Opcodes.ACC_STATIC,
            "registerByPlugin",
            "Z",
            null,
            null,
        ).visitEnd()
        if (withLoadRouterMap) {
            writer.visitMethod(
                Opcodes.ACC_PRIVATE or Opcodes.ACC_STATIC,
                ARouterNames.LOAD_ROUTER_MAP,
                ARouterNames.LOAD_ROUTER_MAP_DESCRIPTOR,
                null,
                null,
            ).apply {
                visitCode()
                visitInsn(Opcodes.ICONST_0)
                visitFieldInsn(
                    Opcodes.PUTSTATIC,
                    ARouterNames.LOGISTICS_CENTER,
                    "registerByPlugin",
                    "Z",
                )
                visitInsn(Opcodes.RETURN)
                visitMaxs(1, 0)
                visitEnd()
            }
        }
        writer.visitEnd()
        return writer.toByteArray()
    }
}
