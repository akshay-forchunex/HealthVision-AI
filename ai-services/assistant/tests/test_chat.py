from types import SimpleNamespace

from fastapi.testclient import TestClient

from app.api.chat import get_client
from app.config import Settings, get_settings
from app.main import app

TOKEN = "test-token"


def use(settings: Settings, client: object | None = None) -> TestClient:
    app.dependency_overrides.clear()
    app.dependency_overrides[get_settings] = lambda: settings
    if client is not None:
        app.dependency_overrides[get_client] = lambda: client
    return TestClient(app)


def settings(**overrides) -> Settings:
    return Settings(_env_file=None, SERVICE_TOKEN=TOKEN, **overrides)


class FakeClient:
    def __init__(self, stop_reason: str, text: str) -> None:
        response = SimpleNamespace(
            stop_reason=stop_reason, model="fake", content=[SimpleNamespace(type="text", text=text)]
        )

        async def create(**_):
            return response

        self.beta = SimpleNamespace(messages=SimpleNamespace(create=create))


def ask(client: TestClient, token: str = TOKEN):
    return client.post("/v1/ask", json={"question": "Any allergies?"}, headers={"X-Service-Token": token})


def test_rejects_a_wrong_token() -> None:
    assert ask(use(settings()), token="nope").status_code == 401


def test_is_unavailable_until_enabled() -> None:
    assert ask(use(settings(llm_enabled=False))).status_code == 503


def test_returns_the_answer() -> None:
    response = ask(use(settings(), FakeClient("end_turn", "None recorded.")))
    assert response.json() == {"answer": "None recorded.", "model": "fake"}


def test_handles_a_refusal() -> None:
    response = ask(use(settings(), FakeClient("refusal", "partial")))
    assert response.json()["answer"] == "The model declined to answer this question."
