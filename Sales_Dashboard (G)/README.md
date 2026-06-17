# 📊 Sales Dashboard

An interactive Sales Dashboard built with **Streamlit**, **Pandas**, and **Plotly**. Explore sales performance through dynamic filters, KPI metrics, and rich visualizations.

---

## ✨ Features

- **Interactive Filters** — Filter by Product, Region, and Date Range via the sidebar
- **Key Performance Indicators** — Total Sales, Total Orders, Average Order Value, and Total Customers
- **Sales Over Time** — Line chart showing daily sales trends
- **Sales by Product** — Bar chart ranking products by revenue
- **Sales by Region** — Donut chart showing regional distribution
- **Top 10 Customers** — Data table of highest-value customers

---

## 🛠 Tech Stack

| Technology | Purpose                 |
|------------|-------------------------|
| Streamlit  | Web dashboard framework |
| Pandas     | Data manipulation       |
| Plotly     | Interactive charts      |

---

## 📁 Project Structure

```
Sales_Dashboard/
├── app.py              # Streamlit dashboard application
├── dataset.py          # Synthetic sales data generator
├── sales_data.csv      # Generated dataset (10,000 records)
├── requirements.txt    # Python dependencies
├── .gitignore          # Git ignore rules
└── README.md           # Project documentation
```

---

## 🚀 Getting Started

### 1. Clone this repository



### 2. Create a virtual environment (optional but recommended)

```bash
python -m venv venv
source venv/bin/activate        # Linux / macOS
venv\Scripts\activate           # Windows
```

### 3. Install dependencies

```bash
pip install -r requirements.txt
```

### 4. Run the dashboard

```bash
streamlit run app.py
```

The app will open automatically in your browser at `http://localhost:8501`.

---

## 🔄 Regenerating the Dataset

If you want to generate a fresh set of 10,000 synthetic sales records:

```bash
python dataset.py
```

This will overwrite `sales_data.csv` with new random data.

---

## 📈 Dashboard Preview



```markdown
![alt text](image.png)
![alt text](image-1.png)

```

---

## 📝 Data Schema

| Column     | Type    | Description                        |
|------------|---------|------------------------------------|
| Date       | Date    | Transaction date (2023–2025)       |
| Product    | String  | Product name (Laptop, Phone, etc.) |
| Region     | String  | Sales region (North, South, etc.)  |
| Customer   | String  | Full name of the customer          |
| Quantity   | Integer | Units purchased                    |
| Price      | Float   | Unit price (with ±15% variance)    |
| Sales      | Float   | Total sale amount (Qty × Price)    |

---


