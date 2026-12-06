package com.sualtikasifi.cizimhafiza.presentation.levelmap

/**
 * Where the ten stops of each world sit on that world's artwork (bg_world_N), as percentages of the picture's
 * width and height, level 1 first. The path is painted into the picture, so the stops are placed by hand.
 */
internal val LevelNodePositions: Map<Int, List<Pair<Float, Float>>> = mapOf(
    1 to listOf(46f to 93f, 60f to 84f, 44f to 76f, 56f to 68f, 66f to 58f, 66f to 49f, 50f to 41f, 62f to 32f, 52f to 23f, 52f to 16f),
    2 to listOf(56f to 91f, 44f to 84f, 54f to 77f, 62f to 70f, 58f to 63f, 64f to 56f, 60f to 49f, 68f to 42f, 54f to 35f, 60f to 29f),
    3 to listOf(50f to 91f, 62f to 84f, 46f to 77f, 58f to 70f, 42f to 63f, 56f to 56f, 64f to 50f, 48f to 44f, 58f to 39f, 50f to 34f),
    4 to listOf(46f to 92f, 58f to 85f, 42f to 78f, 56f to 71f, 44f to 64f, 54f to 57f, 46f to 50f, 58f to 43f, 52f to 36f, 64f to 29f),
    5 to listOf(52f to 91f, 40f to 84.5f, 56f to 78f, 44f to 71.5f, 58f to 65f, 46f to 58.5f, 60f to 52f, 48f to 46f, 58f to 40f, 52f to 34f),
    6 to listOf(46f to 92f, 40f to 85f, 49f to 78f, 44f to 71f, 49f to 64f, 51f to 57f, 55f to 50f, 54f to 43f, 56f to 37f, 50f to 32f),
    7 to listOf(45f to 92f, 56f to 85f, 42f to 78f, 52f to 71f, 40f to 64f, 52f to 57f, 46f to 50f, 52f to 44f, 56f to 38f, 58f to 33f),
    8 to listOf(46f to 92f, 56f to 85f, 42f to 78f, 52f to 71f, 44f to 64f, 54f to 57f, 46f to 50f, 54f to 44f, 60f to 38f, 46f to 33f),
    9 to listOf(46f to 91f, 56f to 84.5f, 44f to 78f, 56f to 71.5f, 44f to 65f, 54f to 58.5f, 46f to 52f, 56f to 46f, 48f to 40f, 52f to 34f)
)

/** The colour of each artwork's bottom edge, which carries on under the panel where the picture ends. */
internal val LevelArtBottomColors: Map<Int, Long> = mapOf(
    1 to 0xFFAF7D2CL,
    2 to 0xFFC2A541L,
    3 to 0xFFC27933L,
    4 to 0xFFD7816CL,
    5 to 0xFFC07430L,
    6 to 0xFFAA7F56L,
    7 to 0xFFC49153L,
    8 to 0xFFD39555L,
    9 to 0xFFC58330L
)
