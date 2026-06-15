import numpy as np
import pandas as pd

np.random.seed(42)
n = 5000

# Generate correlated features
bedrooms = np.random.choice([1, 2, 3, 4, 5, 6], size=n, p=[0.05, 0.15, 0.35, 0.30, 0.12, 0.03])

bathrooms = np.clip(
    bedrooms + np.random.choice([-1, 0, 0.5, 1, 1.5], size=n, p=[0.10, 0.30, 0.25, 0.25, 0.10]),
    1, 6
)

area = bedrooms * 350 + np.random.normal(300, 200, n) + np.random.gamma(2, 200, n)
area = np.clip(area, 400, 8000)

house_age = np.clip(np.random.gamma(2, 15, n), 0, 120).astype(int)

parking = np.clip(
    bedrooms + np.random.choice([-1, 0, 0, 1], size=n, p=[0.15, 0.35, 0.35, 0.15]),
    0, 5
).astype(int)

# Price model (realistic but synthetic)
price = (
    50000
    + area * 180
    + bedrooms * 15000
    + bathrooms * 12000
    + parking * 8000
    - house_age * 800
    + np.random.normal(0, 25000, n)
)
price = np.round(np.clip(price, 50000, 2_500_000), 2)

df = pd.DataFrame({
    "area": np.round(area, 2),
    "bedrooms": bedrooms,
    "bathrooms": bathrooms,
    "house_age": house_age,
    "parking": parking,
    "price": price
})

df.to_csv("house_data.csv", index=False)
print(f"Generated {len(df)} rows and saved to house_data.csv")
