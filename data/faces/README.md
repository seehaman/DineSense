# Face enrolment photos (Phase 2 Task 2)

Put 3–5 clear, front-facing photos per customer in a folder named exactly like the profile in `profiles.csv`:

```
data/faces/Mona/1.jpg  2.jpg  3.jpg
data/faces/Karim/1.jpg 2.jpg  3.jpg
```

- Only people who agreed may be enrolled; ask them before taking photos.
- The brain turns each photo into a numeric face encoding when it starts. Camera frames are never saved.
- **Photos stay on this computer**: `data/faces/*/` is git-ignored, so they are never pushed to GitHub.
- To delete someone's data, delete their folder.
