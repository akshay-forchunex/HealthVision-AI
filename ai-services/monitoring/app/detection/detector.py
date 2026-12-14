"""YOLO pose estimation. Ultralytics (AGPL-3.0) is imported only when first used."""

from functools import lru_cache
from threading import Lock

from app.config import get_settings
from app.detection.rules import Person


class DetectorUnavailable(RuntimeError):
    pass


class YoloDetector:
    def __init__(self, model_path: str) -> None:
        try:
            import cv2
            import numpy
            from ultralytics import YOLO
        except ImportError as error:
            raise DetectorUnavailable("Install requirements-yolo.txt to enable detection") from error
        self._cv2, self._numpy = cv2, numpy
        # The weights are downloaded on first use.
        self._model = YOLO(model_path)
        self._lock = Lock()

    def detect(self, jpeg: bytes) -> list[Person]:
        image = self._cv2.imdecode(self._numpy.frombuffer(jpeg, self._numpy.uint8), self._cv2.IMREAD_COLOR)
        if image is None:
            raise ValueError("Not a readable image")
        with self._lock:
            result = self._model(image, verbose=False, conf=0.4)[0]
        if result.boxes is None or result.keypoints is None:
            return []
        return [
            Person(tuple(box), float(confidence), [tuple(point) for point in points])
            for box, confidence, points in zip(
                result.boxes.xyxy.tolist(), result.boxes.conf.tolist(), result.keypoints.data.tolist()
            )
        ]


@lru_cache
def get_detector() -> YoloDetector:
    return YoloDetector(get_settings().model_path)
