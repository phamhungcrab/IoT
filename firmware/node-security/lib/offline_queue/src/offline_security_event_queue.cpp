#include "offline_security_event_queue.h"

namespace node_sec {

const char* securityEventPriorityToString(SecurityEventPriority priority) {
    switch (priority) {
        case SecurityEventPriority::LOW:
            return "low";
        case SecurityEventPriority::HIGH:
            return "high";
        default:
            return "unknown";
    }
}

const char* securityQueuePushStatusToString(SecurityQueuePushStatus status) {
    switch (status) {
        case SecurityQueuePushStatus::STORED:
            return "stored";
        case SecurityQueuePushStatus::EVICTED_OLD:
            return "evicted_old";
        case SecurityQueuePushStatus::REJECTED_INCOMING:
            return "rejected_incoming";
        default:
            return "unknown";
    }
}

bool BackfillPacer::canAttemptDrain(uint32_t now_ms) const noexcept {
    if (!has_attempted_) {
        return true;
    }
    const uint32_t wait_ms = (current_backoff_ms_ > 0UL) ? current_backoff_ms_ : drain_interval_ms_;
    return static_cast<uint32_t>(now_ms - last_attempt_ms_) >= wait_ms;
}

void BackfillPacer::onSuccess(uint32_t now_ms) noexcept {
    has_attempted_ = true;
    last_attempt_ms_ = now_ms;
    current_backoff_ms_ = 0UL;
}

void BackfillPacer::onFailure(uint32_t now_ms) noexcept {
    has_attempted_ = true;
    last_attempt_ms_ = now_ms;
    if (current_backoff_ms_ == 0UL) {
        current_backoff_ms_ = backoff_initial_ms_;
    } else {
        const uint32_t doubled = (current_backoff_ms_ <= (backoff_max_ms_ / 2UL))
                                     ? (current_backoff_ms_ * 2UL)
                                     : backoff_max_ms_;
        current_backoff_ms_ = doubled;
    }
}

void BackfillPacer::reset() noexcept {
    has_attempted_ = false;
    last_attempt_ms_ = 0UL;
    current_backoff_ms_ = 0UL;
}

}  // namespace node_sec
