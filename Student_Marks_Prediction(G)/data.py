import pandas as pd
import numpy as np

np.random.seed(42)

n = 200

hours_studied = np.random.uniform(1, 35, n)
attendance = np.random.uniform(30, 100, n)
previous_marks = np.random.uniform(15, 95, n)
sleep_hours = np.random.uniform(4, 10, n)
assignments_completed = np.random.uniform(0, 10, n)

# Base trend: more study, attendance, previous marks, sleep, and assignments -> better marks
# Add random noise so the relationship is not perfect
final_marks = (
    0.8 * hours_studied
    + 0.3 * attendance
    + 0.4 * previous_marks
    + 2.5 * sleep_hours
    + 1.5 * assignments_completed
    + np.random.normal(0, 8, n)  # noise
)

# Clip to valid 0-100 range
final_marks = np.clip(final_marks, 5, 98)

SAMPLE_DATA = {
    "hours_studied": np.round(hours_studied, 1).tolist(),
    "attendance": np.round(attendance, 0).astype(int).tolist(),
    "previous_marks": np.round(previous_marks, 1).tolist(),
    "sleep_hours": np.round(sleep_hours, 1).tolist(),
    "assignments_completed": np.round(assignments_completed, 0).astype(int).tolist(),
    "final_marks": np.round(final_marks, 1).tolist(),
}


def load_data() -> pd.DataFrame:
    return pd.DataFrame(SAMPLE_DATA)
