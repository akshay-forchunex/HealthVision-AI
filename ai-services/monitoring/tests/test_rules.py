from app.detection.rules import Person, StreamState, posture

STANDING = Person((100, 50, 180, 350), 0.9, [])
LYING = Person((50, 250, 350, 340), 0.9, [])


def run(state: StreamState, people: list, start: int, count: int) -> list[str]:
    events = []
    for second in range(start, start + count):
        events += [e.type for e in state.update(people, float(second))]
    return events


def test_posture_from_box_shape() -> None:
    assert posture(STANDING) == "upright"
    assert posture(LYING) == "lying"


def test_quick_drop_is_a_fall() -> None:
    state = StreamState()
    assert run(state, [STANDING], 0, 3) == []
    assert run(state, [LYING], 3, 4) == ["FALL"]


def test_leaving_bed_is_a_bed_exit_not_a_fall() -> None:
    state = StreamState()
    assert run(state, [LYING], 0, 4) == []
    assert run(state, [STANDING], 4, 4) == ["BED_EXIT"]


def test_disappearing_from_bed_is_a_bed_exit() -> None:
    state = StreamState()
    run(state, [LYING], 0, 4)
    assert run(state, [], 4, 8) == ["BED_EXIT"]


def test_long_stillness_in_bed() -> None:
    state = StreamState(immobility_seconds=10)
    assert run(state, [LYING], 0, 15) == ["IMMOBILITY"]
