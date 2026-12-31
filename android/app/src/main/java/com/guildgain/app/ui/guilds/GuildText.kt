package com.guildgain.app.ui.guilds

/** "8 members · 2 challenges"; challenges are left out when there are none. */
fun guildLine(members: Int, challenges: Int): String {
    val people = if (members == 1) "1 member" else "$members members"
    return when (challenges) {
        0 -> people
        1 -> "$people · 1 challenge"
        else -> "$people · $challenges challenges"
    }
}
