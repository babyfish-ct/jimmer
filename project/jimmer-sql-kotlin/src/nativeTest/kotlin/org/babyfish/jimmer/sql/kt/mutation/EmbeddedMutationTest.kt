package org.babyfish.jimmer.sql.kt.mutation

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.kt.common.AbstractMutationTest
import org.babyfish.jimmer.sql.kt.model.embedded.*
import org.babyfish.jimmer.sql.kt.model.embedded.p4bug524.*
import kotlin.test.Test

class EmbeddedMutationTest : AbstractMutationTest() {

    @Test
    fun testInsertEmbedded() {
        connectAndExpect({
            sqlClient.entities.forConnection(it).save(
                new(Transform::class).by {
                    id = 2L
                    source().apply {
                        leftTop().apply {
                            x = 10L
                            y = 20L
                        }
                        rightBottom().apply {
                            x = 30L
                            y = 40L
                        }
                    }
                    target().apply {
                        leftTop().apply {
                            x = 50L
                            y = 60L
                        }
                        rightBottom().apply {
                            x = 70L
                            y = 80L
                        }
                    }
                }
            ) {
                setMode(SaveMode.INSERT_ONLY)
            }.totalAffectedRowCount to sqlClient.entities.forConnection(it).findById(
                Transform::class,
                2L
            )
        }) {
            statement {
                sql(
                    """insert into TRANSFORM (ID, `LEFT`, TOP, `RIGHT`, BOTTOM, 
                        |TARGET_LEFT, TARGET_TOP, TARGET_RIGHT, TARGET_BOTTOM) 
                        |values (?, ?, ?, ?, ?, ?, ?, ?, ?)""".trimMargin()
                )
                variables(2L, 10L, 20L, 30L, 40L, 50L, 60L, 70L, 80L)
            }
            statement {
                sql(
                    """select tb_1_.ID, tb_1_.`LEFT`, tb_1_.TOP, tb_1_.`RIGHT`, 
                        |tb_1_.BOTTOM, tb_1_.TARGET_LEFT, tb_1_.TARGET_TOP, 
                        |tb_1_.TARGET_RIGHT, tb_1_.TARGET_BOTTOM 
                        |from TRANSFORM tb_1_ 
                        |where tb_1_.ID in (?)""".trimMargin()
                )
                variables(2L)
            }
            value(
                """(
                    |--->1, 
                    |--->{
                    |--->--->"id":2,
                    |--->--->"source":{
                    |--->--->--->"leftTop":{"x":10,"y":20},
                    |--->--->--->"rightBottom":{"x":30,"y":40}
                    |--->--->},
                    |--->--->"target":{
                    |--->--->--->"leftTop":{"x":50,"y":60},
                    |--->--->--->"rightBottom":{"x":70,"y":80}
                    |--->--->}
                    |--->}
                    |)""".trimMargin()
            )
        }
    }

    @Test
    fun testUpdatePartialEmbedded() {
        connectAndExpect({
            sqlClient.entities.forConnection(it).save(
                new(Transform::class).by {
                    id = 1L
                    source().apply {
                        leftTop().apply {
                            x = 111L
                        }
                    }
                    target().apply {
                        rightBottom().apply {
                            y = 222L
                        }
                    }
                }
            ) {
                setMode(SaveMode.UPDATE_ONLY)
            }.totalAffectedRowCount to sqlClient.entities.forConnection(it).findById(
                Transform::class,
                1L
            )
        }) {
            statement {
                sql(
                    """update TRANSFORM 
                        |set `LEFT` = ?, TARGET_BOTTOM = ? 
                        |where ID = ?""".trimMargin()
                )
                variables(111L, 222L, 1L)
            }
            statement {
                sql(
                    """select tb_1_.ID, tb_1_.`LEFT`, tb_1_.TOP, tb_1_.`RIGHT`, 
                        |tb_1_.BOTTOM, tb_1_.TARGET_LEFT, tb_1_.TARGET_TOP, 
                        |tb_1_.TARGET_RIGHT, tb_1_.TARGET_BOTTOM 
                        |from TRANSFORM tb_1_ 
                        |where tb_1_.ID in (?)""".trimMargin()
                )
                variables(1L)
            }
            value(
                """(
                    |--->1, 
                    |--->{
                    |--->--->"id":1,
                    |--->--->"source":{
                    |--->--->--->"leftTop":{"x":111,"y":120},
                    |--->--->--->"rightBottom":{"x":400,"y":320}
                    |--->--->},
                    |--->--->"target":{
                    |--->--->--->"leftTop":{"x":800,"y":600},
                    |--->--->--->"rightBottom":{"x":1400,"y":222}
                    |--->--->}
                    |--->}
                    |)""".trimMargin()
            )
        }
    }

}
