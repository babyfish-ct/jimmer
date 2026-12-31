package org.babyfish.jimmer.sql.di

import org.babyfish.jimmer.sql.meta.UserIdGenerator

interface UserIdGeneratorProvider : StrategyProvider<UserIdGenerator<*>>
