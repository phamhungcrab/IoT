#include "security_inputs.h"

namespace node_sec {

SecurityInputSampler::SecurityInputSampler()
    : SecurityInputSampler(SecurityInputSamplerConfig{}) {}

SecurityInputSampler::SecurityInputSampler(const SecurityInputSamplerConfig& config)
    : config_(config) {}

void SecurityInputSampler::reset() {
    has_polled_ = false;
    has_valid_sample_ = false;
    last_poll_ms_ = 0UL;
}

MappedSecurityInput SecurityInputSampler::mapRawSample(
    const RawSecurityInputSample& raw,
    const SecurityInputPolarityConfig& polarity) {
    MappedSecurityInput mapped;
    mapped.valid = raw.valid;
    if (!raw.valid) {
        return mapped;
    }

    mapped.pir_motion_detected = (raw.pir_level_high == polarity.pir_motion_active_high);
    mapped.has_reed_switch = raw.has_reed_switch;
    if (raw.has_reed_switch) {
        mapped.door_raw_open = (raw.reed_level_high == polarity.reed_door_open_high);
    }
    mapped.has_alarm_button = raw.has_alarm_button;
    if (raw.has_alarm_button) {
        mapped.alarm_button_pressed =
            (raw.alarm_button_level_high == polarity.alarm_button_active_high);
    }
    mapped.has_mode_button = raw.has_mode_button;
    if (raw.has_mode_button) {
        mapped.mode_button_pressed =
            (raw.mode_button_level_high == polarity.mode_button_active_high);
    }
    mapped.has_door_button = raw.has_door_button;
    if (raw.has_door_button) {
        mapped.door_button_pressed =
            (raw.door_button_level_high == polarity.door_button_active_high);
    }
    return mapped;
}

SecuritySamplerStep SecurityInputSampler::poll(ISecurityInputSource& source,
                                               SecurityController& controller,
                                               uint32_t now_ms) {
    SecuritySamplerStep step;
    step.door_outcome.trigger_source = TriggerSource::REED_SWITCH;
    step.door_outcome.state = controller.state();
    step.motion_outcome.trigger_source = TriggerSource::PIR;
    step.motion_outcome.state = controller.state();
    step.alarm_button_outcome.trigger_source = TriggerSource::PHYSICAL_SWITCH;
    step.alarm_button_outcome.state = controller.state();
    step.mode_button_outcome.trigger_source = TriggerSource::PHYSICAL_SWITCH;
    step.mode_button_outcome.state = controller.state();
    step.door_button_outcome.trigger_source = TriggerSource::PHYSICAL_SWITCH;
    step.door_button_outcome.state = controller.state();
    step.state = controller.state();

    if (has_polled_ &&
        (static_cast<uint32_t>(now_ms - last_poll_ms_) < config_.sample_interval_ms)) {
        return step;
    }

    has_polled_ = true;
    last_poll_ms_ = now_ms;
    step.polled = true;

    const RawSecurityInputSample raw = source.readInputs();
    step.mapped = mapRawSample(raw, config_.polarity);
    step.sample_valid = step.mapped.valid;

    if (!step.mapped.valid) {
        if (has_valid_sample_) {
            // Cancel any pending debounce transition so recovery requires a full valid debounce window.
            if (step.mapped.has_reed_switch) {
                step.door_outcome = controller.updateDoorInput(controller.state().door_open, now_ms);
            }
            step.alarm_button_outcome = controller.updateAlarmToggleButton(false, now_ms);
            step.mode_button_outcome = controller.updateModeToggleButton(false, now_ms);
            step.door_button_outcome = controller.updateDoorToggleButton(false, now_ms);
        }
        step.state = controller.state();
        return step;
    }

    has_valid_sample_ = true;
    if (step.mapped.has_reed_switch) {
        step.door_outcome = controller.updateDoorInput(step.mapped.door_raw_open, now_ms);
    }
    step.motion_outcome = controller.updateMotionInput(step.mapped.pir_motion_detected);
    if (step.mapped.has_alarm_button) {
        step.alarm_button_outcome =
            controller.updateAlarmToggleButton(step.mapped.alarm_button_pressed, now_ms);
    }
    if (step.mapped.has_mode_button) {
        step.mode_button_outcome =
            controller.updateModeToggleButton(step.mapped.mode_button_pressed, now_ms);
    }
    if (step.mapped.has_door_button) {
        step.door_button_outcome =
            controller.updateDoorToggleButton(step.mapped.door_button_pressed, now_ms);
    }
    step.any_alarm_triggered = step.door_outcome.alarm_triggered ||
                               step.motion_outcome.alarm_triggered ||
                               step.alarm_button_outcome.alarm_triggered ||
                               step.mode_button_outcome.alarm_triggered;
    step.state = controller.state();
    return step;
}

}  // namespace node_sec
