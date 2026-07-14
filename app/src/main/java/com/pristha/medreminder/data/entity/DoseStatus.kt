package com.pristha.medreminder.data.entity

/** Dose lifecycle states — see plan §7. TAKEN and MISSED are terminal. */
enum class DoseStatus { PENDING, TAKEN, SNOOZED, MISSED }
