package com.allvens.p90xtracker.data.model

/**
 * Generates the full 13-week (91-day) schedule for each plan type.
 */
object PlanSchedules {

    // Schedules are pure functions of the plan type and get read on every calendar cell,
    // widget dot, and totalDays lookup. Build each one once.
    private val cache = java.util.EnumMap<PlanType, List<ScheduledWorkout>>(PlanType::class.java)

    fun getSchedule(planType: PlanType): List<ScheduledWorkout> =
        synchronized(cache) { cache.getOrPut(planType) { generate(planType) } }

    private fun generate(planType: PlanType): List<ScheduledWorkout> {
        return when (planType) {
            PlanType.P90X_CLASSIC -> generateP90XClassic()
            PlanType.P90X_LEAN -> generateP90XLean()
            PlanType.P90X_DOUBLES -> addP90XDoublesWorkouts(generateP90XClassic())
            PlanType.P90X3_CLASSIC -> generateP90X3Classic()
            PlanType.P90X3_LEAN -> generateP90X3Lean()
            PlanType.P90X3_MASS -> generateP90X3Mass()
            PlanType.P90X3_DOUBLES -> addP90X3DoublesWorkouts(generateP90X3Classic())
            PlanType.HYBRID_P90X_X3 -> generateHybridP90XX3()
        }
    }
    
    /**
     * P90X Doubles: Add morning Cardio X on weeks 5+ for strength days
     * (Mon, Wed, Fri get a second workout)
     */
    private fun addP90XDoublesWorkouts(baseSchedule: List<ScheduledWorkout>): List<ScheduledWorkout> {
        return baseSchedule.map { scheduled ->
            // Doubles start in week 5 (day 29+)
            // Add Cardio X as secondary on Mon/Wed/Fri resistance days (not recovery weeks)
            val dayOfWeek = (scheduled.dayNumber - 1) % 7 // 0=Mon, 2=Wed, 4=Fri
            val isDoublesDay = scheduled.dayNumber >= 29 && 
                               !scheduled.isRecoveryWeek &&
                               scheduled.workout.category == WorkoutCategory.RESISTANCE &&
                               dayOfWeek in listOf(0, 2, 4)
            
            if (isDoublesDay) {
                scheduled.copy(secondaryWorkout = WorkoutData.cardioX)
            } else {
                scheduled
            }
        }
    }
    
    /**
     * P90X3 Doubles: Add a second 30-min workout (Accelerator or Decelerator) on select days
     */
    private fun addP90X3DoublesWorkouts(baseSchedule: List<ScheduledWorkout>): List<ScheduledWorkout> {
        return baseSchedule.map { scheduled ->
            // P90X3 Doubles: second workout on Mon/Wed/Fri (not recovery weeks)
            val dayOfWeek = (scheduled.dayNumber - 1) % 7
            val isDoublesDay = !scheduled.isRecoveryWeek &&
                               scheduled.workout.id != WorkoutData.restDay.id &&
                               dayOfWeek in listOf(0, 2, 4)
            
            if (isDoublesDay) {
                // Alternate between Accelerator and Decelerator
                val secondWorkout = if (scheduled.dayNumber % 2 == 0) 
                    WorkoutData.accelerator else WorkoutData.decelerator
                scheduled.copy(secondaryWorkout = secondWorkout)
            } else {
                scheduled
            }
        }
    }

    private fun generateP90XClassic(): List<ScheduledWorkout> {
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Phase 1: Weeks 1-3
        repeat(3) { weekIndex ->
            schedule.addAll(
                createP90XPhase1Week(dayNumber, weekIndex + 1, phase = 1)
            )
            dayNumber += 7
        }

        // Recovery Week 4
        schedule.addAll(createP90XRecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        // Phase 2: Weeks 5-7
        repeat(3) { weekIndex ->
            schedule.addAll(
                createP90XPhase2Week(dayNumber, weekIndex + 5, phase = 2)
            )
            dayNumber += 7
        }

        // Recovery Week 8
        schedule.addAll(createP90XRecoveryWeek(dayNumber, week = 8))
        dayNumber += 7

        // Phase 3: Weeks 9-12 (alternating Phase 1 and 2)
        repeat(4) { weekIndex ->
            val week = weekIndex + 9
            if (week % 2 == 1) { // Weeks 9, 11
                schedule.addAll(createP90XPhase1Week(dayNumber, week, phase = 3))
            } else { // Weeks 10, 12
                schedule.addAll(createP90XPhase2Week(dayNumber, week, phase = 3))
            }
            dayNumber += 7
        }

        // Final Recovery Week 13
        schedule.addAll(createP90XRecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createP90XPhase1Week(startDay: Int, week: Int, phase: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, phase, WorkoutData.chestAndBack),
            ScheduledWorkout(startDay + 1, week, phase, WorkoutData.plyometrics),
            ScheduledWorkout(startDay + 2, week, phase, WorkoutData.shouldersAndArms),
            ScheduledWorkout(startDay + 3, week, phase, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, phase, WorkoutData.legsAndBack),
            ScheduledWorkout(startDay + 5, week, phase, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, phase, WorkoutData.restDay)
        )
    }

    private fun createP90XPhase2Week(startDay: Int, week: Int, phase: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, phase, WorkoutData.chestShouldersTriceps),
            ScheduledWorkout(startDay + 1, week, phase, WorkoutData.plyometrics),
            ScheduledWorkout(startDay + 2, week, phase, WorkoutData.backAndBiceps),
            ScheduledWorkout(startDay + 3, week, phase, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, phase, WorkoutData.legsAndBack),
            ScheduledWorkout(startDay + 5, week, phase, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, phase, WorkoutData.restDay)
        )
    }

    private fun createP90XRecoveryWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 0, WorkoutData.yogaX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 1, week, 0, WorkoutData.coreSynergistics, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 2, week, 0, WorkoutData.kenpoX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 3, week, 0, WorkoutData.xStretch, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 4, week, 0, WorkoutData.coreSynergistics, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 5, week, 0, WorkoutData.yogaX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 6, week, 0, WorkoutData.restDay, isRecoveryWeek = true)
        )
    }

    private fun generateP90XLean(): List<ScheduledWorkout> {
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Phase 1: Weeks 1-3
        repeat(3) { weekIndex ->
            schedule.addAll(createP90XLeanPhase1Week(dayNumber, weekIndex + 1, phase = 1))
            dayNumber += 7
        }

        // Recovery Week 4
        schedule.addAll(createP90XLeanRecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        // Phase 2: Weeks 5-7
        repeat(3) { weekIndex ->
            schedule.addAll(createP90XLeanPhase2Week(dayNumber, weekIndex + 5, phase = 2))
            dayNumber += 7
        }

        // Recovery Week 8
        schedule.addAll(createP90XLeanRecoveryWeek(dayNumber, week = 8, useCoreSynDay5 = true))
        dayNumber += 7

        // Phase 3: Weeks 9-12
        repeat(4) { weekIndex ->
            val week = weekIndex + 9
            if (week % 2 == 1) {
                schedule.addAll(createP90XLeanPhase3OddWeek(dayNumber, week))
            } else {
                schedule.addAll(createP90XLeanPhase3EvenWeek(dayNumber, week))
            }
            dayNumber += 7
        }

        // Final Recovery Week 13
        schedule.addAll(createP90XLeanRecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createP90XLeanPhase1Week(startDay: Int, week: Int, phase: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, phase, WorkoutData.coreSynergistics),
            ScheduledWorkout(startDay + 1, week, phase, WorkoutData.cardioX),
            ScheduledWorkout(startDay + 2, week, phase, WorkoutData.shouldersAndArms),
            ScheduledWorkout(startDay + 3, week, phase, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, phase, WorkoutData.legsAndBack),
            ScheduledWorkout(startDay + 5, week, phase, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, phase, WorkoutData.restDay)
        )
    }

    private fun createP90XLeanPhase2Week(startDay: Int, week: Int, phase: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, phase, WorkoutData.coreSynergistics),
            ScheduledWorkout(startDay + 1, week, phase, WorkoutData.cardioX),
            ScheduledWorkout(startDay + 2, week, phase, WorkoutData.chestShouldersTriceps),
            ScheduledWorkout(startDay + 3, week, phase, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, phase, WorkoutData.legsAndBack),
            ScheduledWorkout(startDay + 5, week, phase, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, phase, WorkoutData.restDay)
        )
    }

    private fun createP90XLeanRecoveryWeek(
        startDay: Int,
        week: Int,
        useCoreSynDay5: Boolean = false
    ): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 0, WorkoutData.yogaX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 1, week, 0, WorkoutData.coreSynergistics, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 2, week, 0, WorkoutData.kenpoX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 3, week, 0, WorkoutData.xStretch, isRecoveryWeek = true),
            ScheduledWorkout(
                startDay + 4, week, 0,
                if (useCoreSynDay5) WorkoutData.coreSynergistics else WorkoutData.cardioX,
                isRecoveryWeek = true
            ),
            ScheduledWorkout(startDay + 5, week, 0, WorkoutData.yogaX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 6, week, 0, WorkoutData.restDay, isRecoveryWeek = true)
        )
    }

    private fun createP90XLeanPhase3OddWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 3, WorkoutData.chestAndBack),
            ScheduledWorkout(startDay + 1, week, 3, WorkoutData.cardioX),
            ScheduledWorkout(startDay + 2, week, 3, WorkoutData.shouldersAndArms),
            ScheduledWorkout(startDay + 3, week, 3, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, 3, WorkoutData.coreSynergistics),
            ScheduledWorkout(startDay + 5, week, 3, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, 3, WorkoutData.restDay)
        )
    }

    private fun createP90XLeanPhase3EvenWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 3, WorkoutData.chestShouldersTriceps),
            ScheduledWorkout(startDay + 1, week, 3, WorkoutData.cardioX),
            ScheduledWorkout(startDay + 2, week, 3, WorkoutData.backAndBiceps),
            ScheduledWorkout(startDay + 3, week, 3, WorkoutData.yogaX),
            ScheduledWorkout(startDay + 4, week, 3, WorkoutData.coreSynergistics),
            ScheduledWorkout(startDay + 5, week, 3, WorkoutData.kenpoX),
            ScheduledWorkout(startDay + 6, week, 3, WorkoutData.restDay)
        )
    }

    // ==================== P90X3 SCHEDULES ====================

    private fun generateP90X3Classic(): List<ScheduledWorkout> {
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Block 1: Weeks 1-3
        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3Block1Week(dayNumber, weekIndex + 1))
            dayNumber += 7
        }

        // Recovery Week 4
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        // Block 2: Weeks 5-7
        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3Block2Week(dayNumber, weekIndex + 5))
            dayNumber += 7
        }

        // Recovery Week 8
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 8))
        dayNumber += 7

        // Block 3: Weeks 9-12 (alternating)
        repeat(4) { weekIndex ->
            val week = weekIndex + 9
            if (week % 2 == 1) {
                schedule.addAll(createP90X3Block3OddWeek(dayNumber, week))
            } else {
                schedule.addAll(createP90X3Block3EvenWeek(dayNumber, week))
            }
            dayNumber += 7
        }

        // Final Recovery Week 13
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createP90X3Block1Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 1, WorkoutData.totalSynergistics),
            ScheduledWorkout(startDay + 1, week, 1, WorkoutData.agilityX),
            ScheduledWorkout(startDay + 2, week, 1, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 1, WorkoutData.theChallenge),
            ScheduledWorkout(startDay + 4, week, 1, WorkoutData.cvx),
            ScheduledWorkout(startDay + 5, week, 1, WorkoutData.theWarrior),
            ScheduledWorkout(startDay + 6, week, 1, WorkoutData.dynamix)
        )
    }

    private fun createP90X3Block2Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 2, WorkoutData.eccentricUpper),
            ScheduledWorkout(startDay + 1, week, 2, WorkoutData.triometrics),
            ScheduledWorkout(startDay + 2, week, 2, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 2, WorkoutData.eccentricLower),
            ScheduledWorkout(startDay + 4, week, 2, WorkoutData.incinerator),
            ScheduledWorkout(startDay + 5, week, 2, WorkoutData.mmx),
            ScheduledWorkout(startDay + 6, week, 2, WorkoutData.dynamix)
        )
    }

    private fun createP90X3RecoveryWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 0, WorkoutData.isometrix, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 1, week, 0, WorkoutData.dynamix, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 2, week, 0, WorkoutData.accelerator, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 3, week, 0, WorkoutData.pilatesX, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 4, week, 0, WorkoutData.cvx, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 5, week, 0, WorkoutData.x3Yoga, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 6, week, 0, WorkoutData.dynamix, isRecoveryWeek = true)
        )
    }

    private fun createP90X3Block3OddWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 3, WorkoutData.decelerator),
            ScheduledWorkout(startDay + 1, week, 3, WorkoutData.agilityX),
            ScheduledWorkout(startDay + 2, week, 3, WorkoutData.theChallenge),
            ScheduledWorkout(startDay + 3, week, 3, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 4, week, 3, WorkoutData.triometrics),
            ScheduledWorkout(startDay + 5, week, 3, WorkoutData.totalSynergistics),
            ScheduledWorkout(startDay + 6, week, 3, WorkoutData.dynamix)
        )
    }

    private fun createP90X3Block3EvenWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 3, WorkoutData.decelerator),
            ScheduledWorkout(startDay + 1, week, 3, WorkoutData.mmx),
            ScheduledWorkout(startDay + 2, week, 3, WorkoutData.eccentricUpper),
            ScheduledWorkout(startDay + 3, week, 3, WorkoutData.triometrics),
            ScheduledWorkout(startDay + 4, week, 3, WorkoutData.pilatesX),
            ScheduledWorkout(startDay + 5, week, 3, WorkoutData.eccentricLower),
            ScheduledWorkout(startDay + 6, week, 3, WorkoutData.dynamix)
        )
    }

    private fun generateP90X3Lean(): List<ScheduledWorkout> {
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Block 1: Weeks 1-3 (more cardio focus)
        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3LeanBlock1Week(dayNumber, weekIndex + 1))
            dayNumber += 7
        }

        // Recovery Week 4
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        // Block 2: Weeks 5-7
        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3Block2Week(dayNumber, weekIndex + 5))
            dayNumber += 7
        }

        // Recovery Week 8
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 8))
        dayNumber += 7

        // Block 3: Weeks 9-12
        repeat(4) { weekIndex ->
            val week = weekIndex + 9
            if (week % 2 == 1) {
                schedule.addAll(createP90X3Block3OddWeek(dayNumber, week))
            } else {
                schedule.addAll(createP90X3Block3EvenWeek(dayNumber, week))
            }
            dayNumber += 7
        }

        // Final Recovery Week 13
        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createP90X3LeanBlock1Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 1, WorkoutData.accelerator),
            ScheduledWorkout(startDay + 1, week, 1, WorkoutData.theWarrior),
            ScheduledWorkout(startDay + 2, week, 1, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 1, WorkoutData.cvx),
            ScheduledWorkout(startDay + 4, week, 1, WorkoutData.isometrix),
            ScheduledWorkout(startDay + 5, week, 1, WorkoutData.agilityX),
            ScheduledWorkout(startDay + 6, week, 1, WorkoutData.dynamix)
        )
    }

    private fun generateP90X3Mass(): List<ScheduledWorkout> {
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Mass focuses on more resistance, less cardio
        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3MassBlock1Week(dayNumber, weekIndex + 1))
            dayNumber += 7
        }

        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        repeat(3) { weekIndex ->
            schedule.addAll(createP90X3MassBlock2Week(dayNumber, weekIndex + 5))
            dayNumber += 7
        }

        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 8))
        dayNumber += 7

        repeat(4) { weekIndex ->
            schedule.addAll(createP90X3MassBlock3Week(dayNumber, weekIndex + 9))
            dayNumber += 7
        }

        schedule.addAll(createP90X3RecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createP90X3MassBlock1Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 1, WorkoutData.totalSynergistics),
            ScheduledWorkout(startDay + 1, week, 1, WorkoutData.theChallenge),
            ScheduledWorkout(startDay + 2, week, 1, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 1, WorkoutData.incinerator),
            ScheduledWorkout(startDay + 4, week, 1, WorkoutData.dynamix),
            ScheduledWorkout(startDay + 5, week, 1, WorkoutData.theWarrior),
            ScheduledWorkout(startDay + 6, week, 1, WorkoutData.restDay)
        )
    }

    private fun createP90X3MassBlock2Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 2, WorkoutData.eccentricUpper),
            ScheduledWorkout(startDay + 1, week, 2, WorkoutData.eccentricLower),
            ScheduledWorkout(startDay + 2, week, 2, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 2, WorkoutData.incinerator),
            ScheduledWorkout(startDay + 4, week, 2, WorkoutData.dynamix),
            ScheduledWorkout(startDay + 5, week, 2, WorkoutData.theChallenge),
            ScheduledWorkout(startDay + 6, week, 2, WorkoutData.restDay)
        )
    }

    private fun createP90X3MassBlock3Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 3, WorkoutData.eccentricUpper),
            ScheduledWorkout(startDay + 1, week, 3, WorkoutData.eccentricLower),
            ScheduledWorkout(startDay + 2, week, 3, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 3, week, 3, WorkoutData.incinerator),
            ScheduledWorkout(startDay + 4, week, 3, WorkoutData.theChallenge),
            ScheduledWorkout(startDay + 5, week, 3, WorkoutData.totalSynergistics),
            ScheduledWorkout(startDay + 6, week, 3, WorkoutData.restDay)
        )
    }

    // ==================== HYBRID SCHEDULE ====================

    private fun generateHybridP90XX3(): List<ScheduledWorkout> {
        // P90X strength days + P90X3 cardio days
        val schedule = mutableListOf<ScheduledWorkout>()
        var dayNumber = 1

        // Follow P90X structure but swap cardio/yoga with X3 versions
        repeat(3) { weekIndex ->
            schedule.addAll(createHybridPhase1Week(dayNumber, weekIndex + 1))
            dayNumber += 7
        }

        schedule.addAll(createHybridRecoveryWeek(dayNumber, week = 4))
        dayNumber += 7

        repeat(3) { weekIndex ->
            schedule.addAll(createHybridPhase2Week(dayNumber, weekIndex + 5))
            dayNumber += 7
        }

        schedule.addAll(createHybridRecoveryWeek(dayNumber, week = 8))
        dayNumber += 7

        repeat(4) { weekIndex ->
            val week = weekIndex + 9
            if (week % 2 == 1) {
                schedule.addAll(createHybridPhase1Week(dayNumber, week))
            } else {
                schedule.addAll(createHybridPhase2Week(dayNumber, week))
            }
            dayNumber += 7
        }

        schedule.addAll(createHybridRecoveryWeek(dayNumber, week = 13))

        return schedule
    }

    private fun createHybridPhase1Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 1, WorkoutData.chestAndBack), // P90X
            ScheduledWorkout(startDay + 1, week, 1, WorkoutData.triometrics), // X3 instead of Plyo
            ScheduledWorkout(startDay + 2, week, 1, WorkoutData.shouldersAndArms), // P90X
            ScheduledWorkout(startDay + 3, week, 1, WorkoutData.x3Yoga), // X3 instead of 90min Yoga
            ScheduledWorkout(startDay + 4, week, 1, WorkoutData.legsAndBack), // P90X
            ScheduledWorkout(startDay + 5, week, 1, WorkoutData.mmx), // X3 instead of Kenpo
            ScheduledWorkout(startDay + 6, week, 1, WorkoutData.dynamix) // X3 recovery
        )
    }

    private fun createHybridPhase2Week(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 2, WorkoutData.chestShouldersTriceps),
            ScheduledWorkout(startDay + 1, week, 2, WorkoutData.triometrics),
            ScheduledWorkout(startDay + 2, week, 2, WorkoutData.backAndBiceps),
            ScheduledWorkout(startDay + 3, week, 2, WorkoutData.x3Yoga),
            ScheduledWorkout(startDay + 4, week, 2, WorkoutData.legsAndBack),
            ScheduledWorkout(startDay + 5, week, 2, WorkoutData.mmx),
            ScheduledWorkout(startDay + 6, week, 2, WorkoutData.dynamix)
        )
    }

    private fun createHybridRecoveryWeek(startDay: Int, week: Int): List<ScheduledWorkout> {
        return listOf(
            ScheduledWorkout(startDay, week, 0, WorkoutData.x3Yoga, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 1, week, 0, WorkoutData.isometrix, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 2, week, 0, WorkoutData.accelerator, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 3, week, 0, WorkoutData.dynamix, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 4, week, 0, WorkoutData.cvx, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 5, week, 0, WorkoutData.x3Yoga, isRecoveryWeek = true),
            ScheduledWorkout(startDay + 6, week, 0, WorkoutData.restDay, isRecoveryWeek = true)
        )
    }
}
