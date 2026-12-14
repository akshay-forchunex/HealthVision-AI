package com.healthvision.doctor;

import java.time.OffsetDateTime;

public record Slot(OffsetDateTime startsAt, OffsetDateTime endsAt) {
}
