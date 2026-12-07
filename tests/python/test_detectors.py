"""Lab detectors. The real-model tests use the Week 6 lab photo when it is on this Mac (it is course
material, so it is not in the repo) and are skipped otherwise."""
import importlib.util
import tempfile
import unittest
from pathlib import Path

from brain.detectors import enrol

LAB_PHOTO = Path.home() / "Desktop/University/HCI/labs-phase2/week6/people/obama.jpg"
HAVE_PHOTO = LAB_PHOTO.exists()


def installed(module):
    return importlib.util.find_spec(module) is not None


class EnrolTest(unittest.TestCase):
    def test_one_encoding_per_photo_named_by_folder(self):
        root = Path(tempfile.mkdtemp())
        for name, photos in {"Mona": ["1.jpg", "2.png", "notes.txt"], "Karim": ["a.jpeg", "blurry.jpg"]}.items():
            (root / name).mkdir()
            for p in photos:
                (root / name / p).write_text("x")
        encodings, names = enrol(root, lambda photo: None if "blurry" in photo.name else photo.name)
        self.assertEqual(names, ["Karim", "Mona", "Mona"])
        self.assertEqual(encodings, ["a.jpeg", "1.jpg", "2.png"])

    def test_missing_folder_is_empty(self):
        self.assertEqual(enrol(Path("/nonexistent/faces"), lambda p: p), ([], []))


@unittest.skipUnless(HAVE_PHOTO and installed("ultralytics"), "lab photo or ultralytics not available")
class YoloTest(unittest.TestCase):
    def test_lab_photo_has_one_person(self):
        import cv2

        from brain.detectors import YoloProcessor

        y = YoloProcessor()
        line = y.process(cv2.imread(str(LAB_PHOTO)))[0]
        self.assertTrue(line.startswith("SEEN|"))
        self.assertIn("person=1", line)
        self.assertEqual(len(y.boxes), 1)


@unittest.skipUnless(HAVE_PHOTO and installed("deepface"), "lab photo or deepface not available")
class ExpressionTest(unittest.TestCase):
    def test_lab_photo_is_happy_and_needs_smoothing(self):
        import cv2

        from brain.detectors import ExpressionProcessor

        e = ExpressionProcessor()
        img = cv2.imread(str(LAB_PHOTO))
        self.assertEqual(e.read(img)[0], "happy")
        lines = [line for _ in range(12) for line in e.process(img)]
        self.assertEqual(len(lines), 1, "one message once 10 frames agree, then nothing while it stays the same")
        self.assertTrue(lines[0].startswith("EXPR|happy|"))


@unittest.skipUnless(HAVE_PHOTO and installed("face_recognition"), "lab photo or face_recognition not available")
class FaceTest(unittest.TestCase):
    def test_enrolled_face_is_recognised_once_per_5_seconds(self):
        import shutil

        import cv2

        from brain.detectors import FaceProcessor

        folder = Path(tempfile.mkdtemp())
        (folder / "Mona").mkdir()
        shutil.copy(LAB_PHOTO, folder / "Mona" / "1.jpg")
        now = [100.0]
        f = FaceProcessor(folder, clock=lambda: now[0])
        frame = cv2.resize(cv2.imread(str(LAB_PHOTO)), (0, 0), fx=4, fy=4)
        first = f.process(frame)
        self.assertEqual(len(first), 1)
        self.assertTrue(first[0].startswith("FACE|Mona|"))
        self.assertEqual(f.process(frame), [])
        now[0] += 5.1
        self.assertEqual(len(f.process(frame)), 1)

    def test_no_photos_means_no_face_processor(self):
        from brain.detectors import FaceProcessor

        with self.assertRaises(FileNotFoundError):
            FaceProcessor(Path(tempfile.mkdtemp()))


if __name__ == "__main__":
    unittest.main()
