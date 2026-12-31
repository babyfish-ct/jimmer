package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator

interface LogicalDeletedValueGeneratorProvider : StrategyProvider<LogicalDeletedValueGenerator<*>>
