import csv
import random
from datetime import timedelta, datetime

PRODUCTS = ["Laptop", "Phone", "Tablet", "Monitor", "Keyboard", "Mouse"]
REGIONS = ["North", "South", "East", "West"]

FIRST_NAMES = [
    "James", "Mary", "John", "Patricia", "Robert", "Jennifer", "Michael", "Linda",
    "William", "Elizabeth", "David", "Barbara", "Richard", "Susan", "Joseph", "Jessica",
    "Thomas", "Sarah", "Charles", "Karen", "Christopher", "Nancy", "Daniel", "Lisa",
    "Matthew", "Betty", "Anthony", "Margaret", "Mark", "Sandra", "Donald", "Ashley",
    "Steven", "Kimberly", "Paul", "Emily", "Andrew", "Donna", "Joshua", "Michelle",
    "Kenneth", "Dorothy", "Kevin", "Carol", "Brian", "Amanda", "George", "Melissa",
    "Edward", "Deborah", "Ronald", "Stephanie", "Timothy", "Rebecca", "Jason", "Sharon",
    "Jeffrey", "Laura", "Ryan", "Cynthia", "Jacob", "Kathleen", "Gary", "Amy",
    "Nicholas", "Shirley", "Eric", "Angela", "Jonathan", "Helen", "Stephen", "Anna",
    "Larry", "Brenda", "Justin", "Pamela", "Scott", "Nicole", "Brandon", "Emma",
    "Benjamin", "Samantha", "Samuel", "Katherine", "Gregory", "Christine", "Frank", "Debra",
    "Alexander", "Rachel", "Raymond", "Catherine", "Patrick", "Carolyn", "Jack", "Janet",
    "Dennis", "Ruth", "Jerry", "Maria", "Tyler", "Heather", "Aaron", "Diane",
    "Jose", "Virginia", "Adam", "Julie", "Nathan", "Joyce", "Henry", "Victoria",
    "Zachary", "Olivia", "Douglas", "Kelly", "Peter", "Christina", "Kyle", "Lauren",
    "Noah", "Joan", "Ethan", "Evelyn", "Jeremy", "Judith", "Christian", "Megan",
    "Walter", "Cheryl", "Keith", "Andrea", "Roger", "Hannah", "Terry", "Martha",
    "Austin", "Jacqueline", "Sean", "Frances", "Gerald", "Gloria", "Carl", "Ann",
    "Dylan", "Teresa", "Harold", "Kathryn", "Jordan", "Sara", "Jesse", "Janice",
    "Bryan", "Jean", "Lawrence", "Alice", "Arthur", "Madison", "Gabriel", "Doris",
    "Bruce", "Abigail", "Logan", "Julia", "Billy", "Judy", "Joe", "Grace",
    "Alan", "Denise", "Juan", "Amber", "Elijah", "Marilyn", "Willie", "Beverly",
    "Albert", "Danielle", "Wayne", "Theresa", "Randy", "Sophia", "Mason", "Marie",
    "Vincent", "Diana", "Liam", "Brittany", "Roy", "Natalie", "Bobby", "Isabella",
    "Caleb", "Charlotte", "Bradley", "Rose", "Russell", "Alexis", "Lucas", "Kayla",
]

LAST_NAMES = [
    "Smith", "Johnson", "Williams", "Brown", "Jones", "Garcia", "Miller", "Davis",
    "Rodriguez", "Martinez", "Hernandez", "Lopez", "Gonzalez", "Wilson", "Anderson", "Thomas",
    "Taylor", "Moore", "Jackson", "Martin", "Lee", "Perez", "Thompson", "White",
    "Harris", "Sanchez", "Clark", "Ramirez", "Lewis", "Robinson", "Walker", "Young",
    "Allen", "King", "Wright", "Scott", "Torres", "Nguyen", "Hill", "Flores",
    "Green", "Adams", "Nelson", "Baker", "Hall", "Rivera", "Campbell", "Mitchell",
    "Carter", "Roberts", "Gomez", "Phillips", "Evans", "Turner", "Diaz", "Parker",
    "Cruz", "Edwards", "Collins", "Reyes", "Stewart", "Morris", "Morales", "Murphy",
    "Cook", "Rogers", "Gutierrez", "Ortiz", "Morgan", "Cooper", "Peterson", "Bailey",
    "Reed", "Kelly", "Howard", "Ramos", "Kim", "Cox", "Ward", "Richardson",
    "Watson", "Brooks", "Chavez", "Wood", "James", "Bennett", "Gray", "Mendoza",
    "Ruiz", "Hughes", "Price", "Alvarez", "Castillo", "Sanders", "Patel", "Myers",
    "Ross", "Foster", "Jimenez", "Powell", "Jenkins", "Perry", "Russell", "Sullivan",
    "Bell", "Coleman", "Butler", "Henderson", "Barnes", "Gonzales", "Fisher", "Vasquez",
    "Simmons", "Romero", "Jordan", "Patterson", "Alexander", "Hamilton", "Graham", "Reynolds",
    "Griffin", "Wallace", "Moreno", "West", "Cole", "Hayes", "Bryant", "Herrera",
    "Gibson", "Ellis", "Tran", "Medina", "Aguilar", "Stevens", "Murray", "Ford",
    "Castro", "Marshall", "Owens", "Harrison", "Fernandez", "Woods", "Washington", "Kennedy",
    "Wells", "Vargas", "Henry", "Chen", "Freeman", "Webb", "Tucker", "Guan",
    "Burns", "Crawford", "Olson", "Simpson", "Porter", "Hunter", "Gordon", "Mendez",
    "Silva", "Shaw", "Snyder", "Mason", "Dixon", "Munoz", "Hunt", "Hicks",
    "Holmes", "Palmer", "Wagner", "Black", "Robertson", "Boyd", "Rose", "Stone",
    "Salazar", "Fox", "Warren", "Mills", "Meyer", "Rice", "Schmidt", "Garza",
    "Daniels", "Ferguson", "Nichols", "Stephens", "Soto", "Weaver", "Ryan", "Gardner",
    "Payne", "Grant", "Dunn", "Kelley", "Spencer", "Hawkins", "Arnold", "Pierce",
]

PRICE_MAP = {
    "Laptop": 999,
    "Phone": 699,
    "Tablet": 449,
    "Monitor": 299,
    "Keyboard": 79,
    "Mouse": 49,
}


def generate_customer() -> str:
    return f"{random.choice(FIRST_NAMES)} {random.choice(LAST_NAMES)}"


def generate_date() -> str:
    start = datetime(2023, 1, 1)
    end = datetime(2025, 12, 31)
    delta = end - start
    random_days = random.randint(0, delta.days)
    date = start + timedelta(days=random_days)
    return date.strftime("%Y-%m-%d")


def generate_record() -> dict:
    product = random.choice(PRODUCTS)
    region = random.choice(REGIONS)
    customer = generate_customer()
    quantity = random.randint(1, 20)
    base_price = PRICE_MAP[product]
    price = round(base_price * random.uniform(0.85, 1.15), 2)
    sales = round(quantity * price, 2)
    return {
        "Date": generate_date(),
        "Product": product,
        "Region": region,
        "Customer": customer,
        "Quantity": quantity,
        "Price": price,
        "Sales": sales,
    }


def main() -> None:
    records = [generate_record() for _ in range(10_000)]

    with open("sales_data.csv", "w", newline="") as f:
        writer = csv.DictWriter(
            f,
            fieldnames=["Date", "Product", "Region", "Customer", "Quantity", "Price", "Sales"],
        )
        writer.writeheader()
        writer.writerows(records)

    print("Generated 10,000 sales records in sales_data.csv")


if __name__ == "__main__":
    main()
