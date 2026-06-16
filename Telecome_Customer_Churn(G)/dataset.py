import csv
import random

random.seed(42)

CONTRACT_TYPES = ["Month-to-month", "One year", "Two year"]


def generate_row():
    customer_age = random.randint(18, 80)
    tenure_months = random.randint(0, 72)
    monthly_charges = round(random.uniform(20.0, 120.0), 2)
    support_calls = random.randint(0, 10)
    contract_type = random.choice(CONTRACT_TYPES)
    internet_usage = round(random.uniform(0.0, 1000.0), 2)
    payment_delay_days = random.randint(0, 60)

    score = 0.0
    score += support_calls * 1.2
    score += payment_delay_days * 0.25
    score -= tenure_months * 0.18
    score += monthly_charges * 0.05
    score -= internet_usage * 0.004

    if contract_type == "Month-to-month":
        score += 4.5
    elif contract_type == "One year":
        score -= 1.5
    else:
        score -= 4.5

    if customer_age < 30:
        score += 1.5
    elif customer_age > 60:
        score -= 1.5

    prob = 1 / (1 + 2.71828 ** (-score / 2))
    if prob < 0:
        prob = 0.0
    if prob > 1:
        prob = 1.0

    churn = 1 if random.random() < prob else 0

    return [
        customer_age,
        tenure_months,
        monthly_charges,
        support_calls,
        contract_type,
        internet_usage,
        payment_delay_days,
        churn,
    ]


def main():
    headers = [
        "customer_age",
        "tenure_months",
        "monthly_charges",
        "support_calls",
        "contract_type",
        "internet_usage",
        "payment_delay_days",
        "churn",
    ]
    rows = [generate_row() for _ in range(10000)]

    with open("data.csv", "w", newline="") as f:
        writer = csv.writer(f)
        writer.writerow(headers)
        writer.writerows(rows)


if __name__ == "__main__":
    main()
