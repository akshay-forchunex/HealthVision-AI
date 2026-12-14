"""Turns a stream of detected people into ward events. Pure logic: no model, no images.

These are simple heuristics for demonstration. They miss events and raise false alarms.
"""

from dataclasses import dataclass, field
from math import hypot

SHOULDERS, HIPS = (5, 6), (11, 12)
MIN_KEYPOINT_CONFIDENCE = 0.4

FALL_WINDOW = 2.5  # upright to lying faster than this counts as a fall
SETTLED_FRAMES = 3
ABSENCE_SECONDS = 5.0
STILLNESS = 0.03  # movement below this fraction of the box diagonal is "not moving"


@dataclass(frozen=True)
class Person:
    box: tuple[float, float, float, float]  # x1, y1, x2, y2
    confidence: float
    keypoints: list[tuple[float, float, float]]  # x, y, confidence (COCO order)


@dataclass(frozen=True)
class Event:
    type: str
    confidence: float


def _midpoint(person: Person, indices: tuple[int, int]) -> tuple[float, float] | None:
    points = [
        person.keypoints[i]
        for i in indices
        if i < len(person.keypoints) and person.keypoints[i][2] >= MIN_KEYPOINT_CONFIDENCE
    ]
    if not points:
        return None
    return sum(p[0] for p in points) / len(points), sum(p[1] for p in points) / len(points)


def posture(person: Person) -> str:
    """'upright' or 'lying', from the torso angle; box shape when the torso is hidden."""
    shoulders, hips = _midpoint(person, SHOULDERS), _midpoint(person, HIPS)
    if shoulders and hips:
        return "lying" if abs(hips[0] - shoulders[0]) > abs(hips[1] - shoulders[1]) else "upright"
    x1, y1, x2, y2 = person.box
    return "lying" if (x2 - x1) > 1.3 * (y2 - y1) else "upright"


@dataclass
class StreamState:
    """What has been seen so far on one camera stream."""

    immobility_seconds: int = 600
    last_upright: float | None = None
    lying_frames: int = 0
    upright_frames: int = 0
    in_bed: bool = False
    fall_candidate: bool = False
    last_seen: float | None = None
    anchor: tuple[float, float] | None = None
    anchor_since: float = 0.0
    last_update: float = field(default=0.0)

    def update(self, people: list[Person], now: float) -> list[Event]:
        self.last_update = now
        if not people:
            return self._absent(now)

        person = max(people, key=lambda p: p.confidence)
        self.last_seen = now
        events: list[Event] = []
        current = posture(person)

        if current == "lying":
            self.upright_frames = 0
            if self.lying_frames == 0:
                self.fall_candidate = self.last_upright is not None and now - self.last_upright <= FALL_WINDOW
            self.lying_frames += 1
            if self.fall_candidate and self.lying_frames == 2:
                events.append(Event("FALL", person.confidence))
                self.in_bed = False
            elif not self.fall_candidate and self.lying_frames >= SETTLED_FRAMES:
                self.in_bed = True
        else:
            self.lying_frames = 0
            self.fall_candidate = False
            self.last_upright = now
            self.upright_frames += 1
            if self.in_bed and self.upright_frames >= SETTLED_FRAMES:
                events.append(Event("BED_EXIT", person.confidence))
                self.in_bed = False

        events.extend(self._immobility(person, current, now))
        return events

    def _absent(self, now: float) -> list[Event]:
        self.anchor = None
        if self.in_bed and self.last_seen is not None and now - self.last_seen >= ABSENCE_SECONDS:
            self.in_bed = False
            return [Event("BED_EXIT", 0.5)]
        return []

    def _immobility(self, person: Person, current: str, now: float) -> list[Event]:
        x1, y1, x2, y2 = person.box
        centre = ((x1 + x2) / 2, (y1 + y2) / 2)
        moved = self.anchor is None or hypot(centre[0] - self.anchor[0], centre[1] - self.anchor[1]) > (
            STILLNESS * hypot(x2 - x1, y2 - y1)
        )
        if moved or current != "lying":
            self.anchor, self.anchor_since = centre, now
            return []
        if now - self.anchor_since >= self.immobility_seconds:
            self.anchor_since = now
            return [Event("IMMOBILITY", person.confidence)]
        return []
