package org.babyfish.jimmer.sql.ast.impl.table

import org.objectweb.asm.Handle
import org.objectweb.asm.tree.*
import java.util.IdentityHashMap
import java.util.Objects

object InsnListUtils {

    @JvmStatic
    fun eraseLambdaMagicNumber(list: InsnList) {
        for (insn in list) {
            when (insn) {
                is MethodInsnNode -> {
                    insn.owner = eraseLambdaMagicNumber(insn.owner)
                    insn.name = eraseLambdaMagicNumber(insn.name)
                    insn.desc = eraseLambdaMagicNumber(insn.desc)
                }
                is FieldInsnNode -> {
                    insn.owner = eraseLambdaMagicNumber(insn.owner)
                    insn.name = eraseLambdaMagicNumber(insn.name)
                    insn.desc = eraseLambdaMagicNumber(insn.desc)
                }
                is InvokeDynamicInsnNode -> {
                    for (i in insn.bsmArgs.indices) {
                        val arg = insn.bsmArgs[i]
                        if (arg is Handle) {
                            insn.bsmArgs[i] = Handle(
                                arg.tag,
                                eraseLambdaMagicNumber(arg.owner),
                                eraseLambdaMagicNumber(arg.name),
                                eraseLambdaMagicNumber(arg.desc),
                                arg.isInterface
                            )
                        }
                    }
                    insn.desc = eraseLambdaMagicNumber(insn.desc)
                }
                is TypeInsnNode -> {
                    insn.desc = eraseLambdaMagicNumber(insn.desc)
                }
                is MultiANewArrayInsnNode -> {
                    insn.desc = eraseLambdaMagicNumber(insn.desc)
                }
            }
        }
    }

    private fun eraseLambdaMagicNumber(value: String?): String? =
        value?.replace(Regex("\\$\\d+"), "")

    @JvmStatic
    fun hashCode(list: InsnList?): Int {
        if (list == null) {
            return 0
        }
        var result = 1
        val labelPositions = buildLabelPositionMap(list)
        for (i in 0 until list.size()) {
            val insn = list.get(i)
            result = 31 * result + insnHashCode(insn, labelPositions)
        }
        return result
    }

    @JvmStatic
    fun equals(list1: InsnList?, list2: InsnList?): Boolean {
        if (list1 === list2) {
            return true
        }
        if (list1 == null || list2 == null) {
            return false
        }
        if (list1.size() != list2.size()) {
            return false
        }
        val labelPositions1 = buildLabelPositionMap(list1)
        val labelPositions2 = buildLabelPositionMap(list2)
        for (i in 0 until list1.size()) {
            val insn1 = list1.get(i)
            val insn2 = list2.get(i)
            if (!compareInsnNodes(insn1, insn2, labelPositions1, labelPositions2)) {
                return false
            }
        }
        return true
    }

    private fun buildLabelPositionMap(list: InsnList): Map<LabelNode, Int> {
        val map = IdentityHashMap<LabelNode, Int>()
        for (i in 0 until list.size()) {
            val insn = list.get(i)
            if (insn is LabelNode) {
                map[insn] = i
            }
        }
        return map
    }

    private fun compareInsnNodes(
        n1: AbstractInsnNode,
        n2: AbstractInsnNode,
        positions1: Map<LabelNode, Int>,
        positions2: Map<LabelNode, Int>
    ): Boolean {
        if (n1.opcode != n2.opcode) return false
        if (n1.type != n2.type) return false

        return when (n1.type) {
            AbstractInsnNode.INSN -> true

            AbstractInsnNode.INT_INSN ->
                (n1 as IntInsnNode).operand == (n2 as IntInsnNode).operand

            AbstractInsnNode.VAR_INSN ->
                (n1 as VarInsnNode).`var` == (n2 as VarInsnNode).`var`

            AbstractInsnNode.TYPE_INSN ->
                Objects.equals((n1 as TypeInsnNode).desc, (n2 as TypeInsnNode).desc)

            AbstractInsnNode.FIELD_INSN -> {
                val f1 = n1 as FieldInsnNode
                val f2 = n2 as FieldInsnNode
                Objects.equals(f1.owner, f2.owner) &&
                    Objects.equals(f1.name, f2.name) &&
                    Objects.equals(f1.desc, f2.desc)
            }

            AbstractInsnNode.METHOD_INSN -> {
                val m1 = n1 as MethodInsnNode
                val m2 = n2 as MethodInsnNode
                Objects.equals(m1.owner, m2.owner) &&
                    Objects.equals(m1.name, m2.name) &&
                    Objects.equals(m1.desc, m2.desc)
            }

            AbstractInsnNode.INVOKE_DYNAMIC_INSN -> {
                val id1 = n1 as InvokeDynamicInsnNode
                val id2 = n2 as InvokeDynamicInsnNode
                Objects.equals(id1.name, id2.name) &&
                    Objects.equals(id1.desc, id2.desc) &&
                    Objects.equals(id1.bsm, id2.bsm) &&
                    id1.bsmArgs.contentEquals(id2.bsmArgs)
            }

            AbstractInsnNode.JUMP_INSN -> {
                val label1 = (n1 as JumpInsnNode).label
                val label2 = (n2 as JumpInsnNode).label
                positions1[label1] == positions2[label2]
            }

            AbstractInsnNode.LABEL -> true

            AbstractInsnNode.LDC_INSN ->
                Objects.equals((n1 as LdcInsnNode).cst, (n2 as LdcInsnNode).cst)

            AbstractInsnNode.IINC_INSN -> {
                val i1 = n1 as IincInsnNode
                val i2 = n2 as IincInsnNode
                i1.`var` == i2.`var` && i1.incr == i2.incr
            }

            AbstractInsnNode.TABLESWITCH_INSN -> {
                val ts1 = n1 as TableSwitchInsnNode
                val ts2 = n2 as TableSwitchInsnNode
                when {
                    ts1.min != ts2.min || ts1.max != ts2.max -> false
                    positions1[ts1.dflt] != positions2[ts2.dflt] -> false
                    ts1.labels.size != ts2.labels.size -> false
                    else -> (0 until ts1.labels.size).all { i ->
                        positions1[ts1.labels[i]] == positions2[ts2.labels[i]]
                    }
                }
            }

            AbstractInsnNode.LOOKUPSWITCH_INSN -> {
                val ls1 = n1 as LookupSwitchInsnNode
                val ls2 = n2 as LookupSwitchInsnNode
                when {
                    positions1[ls1.dflt] != positions2[ls2.dflt] -> false
                    ls1.keys != ls2.keys -> false
                    ls1.labels.size != ls2.labels.size -> false
                    else -> (0 until ls1.labels.size).all { i ->
                        positions1[ls1.labels[i]] == positions2[ls2.labels[i]]
                    }
                }
            }

            AbstractInsnNode.MULTIANEWARRAY_INSN -> {
                val ma1 = n1 as MultiANewArrayInsnNode
                val ma2 = n2 as MultiANewArrayInsnNode
                Objects.equals(ma1.desc, ma2.desc) && ma1.dims == ma2.dims
            }

            else -> throw IllegalArgumentException("Unknown instruction type: ${n1.type}")
        }
    }

    private fun insnHashCode(
        insn: AbstractInsnNode,
        labelPositions: Map<LabelNode, Int>
    ): Int {
        var result = insn.opcode

        when (insn.type) {
            AbstractInsnNode.INSN -> {}

            AbstractInsnNode.INT_INSN ->
                result = 31 * result + (insn as IntInsnNode).operand

            AbstractInsnNode.VAR_INSN ->
                result = 31 * result + (insn as VarInsnNode).`var`

            AbstractInsnNode.TYPE_INSN ->
                result = 31 * result + Objects.hashCode((insn as TypeInsnNode).desc)

            AbstractInsnNode.FIELD_INSN -> {
                val f = insn as FieldInsnNode
                result = 31 * result + Objects.hashCode(f.owner)
                result = 31 * result + Objects.hashCode(f.name)
                result = 31 * result + Objects.hashCode(f.desc)
            }

            AbstractInsnNode.METHOD_INSN -> {
                val m = insn as MethodInsnNode
                result = 31 * result + Objects.hashCode(m.owner)
                result = 31 * result + Objects.hashCode(m.name)
                result = 31 * result + Objects.hashCode(m.desc)
            }

            AbstractInsnNode.INVOKE_DYNAMIC_INSN -> {
                val id = insn as InvokeDynamicInsnNode
                result = 31 * result + Objects.hashCode(id.name)
                result = 31 * result + Objects.hashCode(id.desc)
                result = 31 * result + Objects.hashCode(id.bsm)
                result = 31 * result + id.bsmArgs.contentHashCode()
            }

            AbstractInsnNode.JUMP_INSN -> {
                val label = (insn as JumpInsnNode).label
                result = 31 * result + labelPositions.getValue(label)
            }

            AbstractInsnNode.LABEL -> {}

            AbstractInsnNode.LDC_INSN ->
                result = 31 * result + Objects.hashCode((insn as LdcInsnNode).cst)

            AbstractInsnNode.IINC_INSN -> {
                val iinc = insn as IincInsnNode
                result = 31 * result + iinc.`var`
                result = 31 * result + iinc.incr
            }

            AbstractInsnNode.TABLESWITCH_INSN -> {
                val ts = insn as TableSwitchInsnNode
                result = 31 * result + ts.min
                result = 31 * result + ts.max
                result = 31 * result + labelPositions.getValue(ts.dflt)
                for (l in ts.labels) {
                    result = 31 * result + labelPositions.getValue(l)
                }
            }

            AbstractInsnNode.LOOKUPSWITCH_INSN -> {
                val ls = insn as LookupSwitchInsnNode
                result = 31 * result + labelPositions.getValue(ls.dflt)
                result = 31 * result + ls.keys.hashCode()
                for (l in ls.labels) {
                    result = 31 * result + labelPositions.getValue(l)
                }
            }

            AbstractInsnNode.MULTIANEWARRAY_INSN -> {
                val ma = insn as MultiANewArrayInsnNode
                result = 31 * result + Objects.hashCode(ma.desc)
                result = 31 * result + ma.dims
            }

            else -> throw IllegalArgumentException("Unknown instruction type: ${insn.type}")
        }

        return result
    }
}
