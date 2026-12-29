package com.munserv.ai.domain

import com.fasterxml.jackson.annotation.JsonValue

/** A part of MunServ that asks the AI service; [KEY_TEST] is the pod chief's test of the key. */
enum class AiHelper(
    @get:JsonValue val wireValue: String,
) {
    PHOTO_CHECK("photo_check"),
    REPORT_SUGGESTION("report_suggestion"),
    DUPLICATE_HINT("duplicate_hint"),
    KEY_TEST("key_test"),
}

/** Why no helper asks the AI service. Where several hold, the first in this order is told. */
enum class AiOffReason(
    @get:JsonValue val wireValue: String,
) {
    NO_KEY("no_key"),
    KEY_UNREADABLE("key_unreadable"),
    PRIVACY_NOTICE("privacy_notice"),
    KEY_REFUSED("key_refused"),
    LIMIT_REACHED("limit_reached"),
}
