package com.allvens.p90xtracker.data.model

/**
 * All workout definitions for P90X and P90X3 programs
 */
object WorkoutData {

    // ==================== P90X WORKOUTS ====================

    val chestAndBack = Workout(
        id = "p90x_chest_back",
        name = "Chest & Back",
        description = "Push-ups and pull-ups to build your upper body foundation.",
        duration = 53,
        category = WorkoutCategory.RESISTANCE,
        hasAbRipper = true
    )

    val plyometrics = Workout(
        id = "p90x_plyo",
        name = "Plyometrics",
        description = "Jump training cardio. The mother of all P90X workouts.",
        duration = 58,
        category = WorkoutCategory.PLYOMETRICS
    )

    val shouldersAndArms = Workout(
        id = "p90x_shoulders_arms",
        name = "Shoulders & Arms",
        description = "Targeted resistance training for sculpted arms and shoulders.",
        duration = 60,
        category = WorkoutCategory.RESISTANCE,
        hasAbRipper = true
    )

    val yogaX = Workout(
        id = "p90x_yoga",
        name = "Yoga X",
        description = "90 minutes of yoga for flexibility, balance, and strength.",
        duration = 92,
        category = WorkoutCategory.YOGA
    )

    val legsAndBack = Workout(
        id = "p90x_legs_back",
        name = "Legs & Back",
        description = "Squats, lunges, and pull-ups for lower body and back.",
        duration = 58,
        category = WorkoutCategory.RESISTANCE,
        hasAbRipper = true
    )

    val kenpoX = Workout(
        id = "p90x_kenpo",
        name = "Kenpo X",
        description = "Martial arts cardio with punches, kicks, and blocks.",
        duration = 55,
        category = WorkoutCategory.MARTIAL_ARTS
    )

    val xStretch = Workout(
        id = "p90x_stretch",
        name = "X Stretch",
        description = "Full-body stretching for recovery and flexibility.",
        duration = 57,
        category = WorkoutCategory.STRETCH
    )

    val coreSynergistics = Workout(
        id = "p90x_core_syn",
        name = "Core Synergistics",
        description = "Total-body core workout combining strength and cardio.",
        duration = 57,
        category = WorkoutCategory.CORE
    )

    val chestShouldersTriceps = Workout(
        id = "p90x_chest_shoulders_tri",
        name = "Chest, Shoulders & Triceps",
        description = "Pushing muscles workout for Phase 2.",
        duration = 55,
        category = WorkoutCategory.RESISTANCE,
        hasAbRipper = true
    )

    val backAndBiceps = Workout(
        id = "p90x_back_biceps",
        name = "Back & Biceps",
        description = "Pulling muscles workout for Phase 2.",
        duration = 51,
        category = WorkoutCategory.RESISTANCE,
        hasAbRipper = true
    )

    val cardioX = Workout(
        id = "p90x_cardio",
        name = "Cardio X",
        description = "Mixed cardio routine combining yoga, plyo, and kenpo.",
        duration = 43,
        category = WorkoutCategory.CARDIO
    )

    val abRipperX = Workout(
        id = "p90x_ab_ripper",
        name = "Ab Ripper X",
        description = "339 ab moves in 16 minutes. Brutal but effective.",
        duration = 16,
        category = WorkoutCategory.CORE
    )

    // P90X REST
    val restDay = Workout(
        id = "rest",
        name = "Rest Day",
        description = "Recovery is when your muscles grow. Rest up!",
        duration = 0,
        category = WorkoutCategory.RECOVERY
    )

    // ==================== P90X3 WORKOUTS ====================

    val totalSynergistics = Workout(
        id = "p90x3_total_syn",
        name = "Total Synergistics",
        description = "Full-body functional resistance training.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val agilityX = Workout(
        id = "p90x3_agility",
        name = "Agility X",
        description = "Agility and plyometric cardio.",
        duration = 30,
        category = WorkoutCategory.PLYOMETRICS
    )

    val x3Yoga = Workout(
        id = "p90x3_yoga",
        name = "X3 Yoga",
        description = "30-minute power yoga routine.",
        duration = 30,
        category = WorkoutCategory.YOGA
    )

    val theChallenge = Workout(
        id = "p90x3_challenge",
        name = "The Challenge",
        description = "Push-ups and pull-ups chest/back challenge.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val cvx = Workout(
        id = "p90x3_cvx",
        name = "CVX",
        description = "Cardio with weights. High-intensity intervals.",
        duration = 30,
        category = WorkoutCategory.CARDIO
    )

    val theWarrior = Workout(
        id = "p90x3_warrior",
        name = "The Warrior",
        description = "Mixed calisthenics, no equipment, total-body.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val dynamix = Workout(
        id = "p90x3_dynamix",
        name = "Dynamix",
        description = "Recovery/stretch mobility workout.",
        duration = 30,
        category = WorkoutCategory.STRETCH
    )

    val isometrix = Workout(
        id = "p90x3_isometrix",
        name = "Isometrix",
        description = "Isometric holds for balance and core.",
        duration = 30,
        category = WorkoutCategory.CORE
    )

    val accelerator = Workout(
        id = "p90x3_accelerator",
        name = "Accelerator",
        description = "Cardio speed routine.",
        duration = 30,
        category = WorkoutCategory.CARDIO
    )

    val pilatesX = Workout(
        id = "p90x3_pilates",
        name = "Pilates X",
        description = "Core-focused Pilates workout.",
        duration = 30,
        category = WorkoutCategory.CORE
    )

    val eccentricUpper = Workout(
        id = "p90x3_eccentric_upper",
        name = "Eccentric Upper",
        description = "Time-under-tension upper-body lifting.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val triometrics = Workout(
        id = "p90x3_triometrics",
        name = "Triometrics",
        description = "Advanced plyometric legs workout.",
        duration = 30,
        category = WorkoutCategory.PLYOMETRICS
    )

    val eccentricLower = Workout(
        id = "p90x3_eccentric_lower",
        name = "Eccentric Lower",
        description = "Time-under-tension lower-body workout.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val incinerator = Workout(
        id = "p90x3_incinerator",
        name = "Incinerator",
        description = "Upper-body burnout workout.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    val mmx = Workout(
        id = "p90x3_mmx",
        name = "MMX",
        description = "Mixed Martial Arts Extreme. Fast-paced MMA cardio.",
        duration = 30,
        category = WorkoutCategory.MARTIAL_ARTS
    )

    val decelerator = Workout(
        id = "p90x3_decelerator",
        name = "Decelerator",
        description = "Full-body power moves.",
        duration = 30,
        category = WorkoutCategory.RESISTANCE
    )

    // All workouts map for quick lookup
    val allWorkouts: Map<String, Workout> = listOf(
        chestAndBack, plyometrics, shouldersAndArms, yogaX, legsAndBack,
        kenpoX, xStretch, coreSynergistics, chestShouldersTriceps, backAndBiceps,
        cardioX, abRipperX, restDay,
        totalSynergistics, agilityX, x3Yoga, theChallenge, cvx, theWarrior,
        dynamix, isometrix, accelerator, pilatesX, eccentricUpper, triometrics,
        eccentricLower, incinerator, mmx, decelerator
    ).associateBy { it.id }
}
