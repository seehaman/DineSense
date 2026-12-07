# DineSense

A tangible smart restaurant ordering table (HCI course project, ESLSCA, Fall 2026).

Full run instructions and controls are added in Phase 6.

## Third-party

| What | Used for | License | Source |
|---|---|---|---|
| **FlatLaf 3.8** (`table/lib/flatlaf-3.8.jar`) | Dark look and feel for the Swing windows | Apache-2.0 | https://github.com/JFormDesigner/FlatLaf, Maven Central `com.formdev:flatlaf:3.8` (SHA-1 checked) |
| **TUIO11_JAVA** (`table/lib/libTUIO.jar`) | Lab 1 TUIO client for reacTIVision | LGPL-3.0 (`table/lib/libTUIO-LICENSE.txt`) | Course Lab 1, https://github.com/mkalten/TUIO11_JAVA |
| reacTIVision 1.5.1 | Finds the fiducial markers | GPL | Course Lab 1, https://reactivision.sourceforge.net |
| MediaPipe, OpenCV, DollarPy, bleak | Gestures and Bluetooth (Labs 3 and Week 5) | Apache-2.0 / Apache-2.0 / MIT / MIT | `requirements.txt` |

Fonts are the macOS system fonts Avenir Next (English) and Geeza Pro (Arabic); nothing is bundled.
No application code was copied from GitHub; FlatLaf is used as a library only.
