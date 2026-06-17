import streamlit as st
import pandas as pd
import plotly.express as px

st.set_page_config(page_title="Sales Dashboard", layout="wide")

st.markdown(
    """
    <style>
    .block-container {
        padding-top: 2rem;
        padding-bottom: 2rem;
    }
    .metric-card {
        background-color: #ffffff;
        border: 1px solid #e6e6e6;
        border-radius: 12px;
        padding: 20px 16px;
        box-shadow: 0 2px 8px rgba(0,0,0,0.04);
    }
    .metric-label {
        font-size: 13px;
        color: #666666;
        font-weight: 500;
        letter-spacing: 0.3px;
        text-transform: uppercase;
        margin-bottom: 6px;
    }
    .metric-value {
        font-size: 28px;
        color: #111111;
        font-weight: 700;
    }
    .section-title {
        font-size: 18px;
        font-weight: 600;
        color: #1a1a1a;
        margin-bottom: 12px;
        margin-top: 8px;
    }
    div[data-testid="stMetricValue"] {
        font-size: 26px;
        font-weight: 700;
        color: #1a1a1a;
    }
    div[data-testid="stMetricLabel"] {
        font-size: 12px;
        font-weight: 600;
        color: #666666;
        text-transform: uppercase;
        letter-spacing: 0.5px;
    }
    div[data-testid="stMetricDelta"] {
        font-size: 13px;
    }
    </style>
    """,
    unsafe_allow_html=True,
)

st.markdown("<h1 style='font-size: 32px; font-weight: 700; margin-bottom: 4px;'>📊 Sales Dashboard</h1>", unsafe_allow_html=True)
st.markdown("<p style='color: #666666; font-size: 14px; margin-bottom: 24px;'>Track performance, identify trends, and discover insights.</p>", unsafe_allow_html=True)
st.divider()

df = pd.read_csv("sales_data.csv")
df["Date"] = pd.to_datetime(df["Date"])

st.sidebar.markdown("### 🔍 Filters")

products = df["Product"].unique().tolist()
selected_products = st.sidebar.multiselect("Product", products, default=products)

regions = df["Region"].unique().tolist()
selected_regions = st.sidebar.multiselect("Region", regions, default=regions)

min_date = df["Date"].min().date()
max_date = df["Date"].max().date()
start_date, end_date = st.sidebar.date_input(
    "Date Range",
    value=(min_date, max_date),
    min_value=min_date,
    max_value=max_date,
)

filtered_df = df[
    (df["Product"].isin(selected_products))
    & (df["Region"].isin(selected_regions))
    & (df["Date"] >= pd.to_datetime(start_date))
    & (df["Date"] <= pd.to_datetime(end_date))
]

total_sales = filtered_df["Sales"].sum()
total_orders = len(filtered_df)
avg_order_value = filtered_df["Sales"].mean() if len(filtered_df) > 0 else 0
total_customers = filtered_df["Customer"].nunique()

with st.container():
    st.markdown("<p class='section-title'>📈 Key Performance Indicators</p>", unsafe_allow_html=True)
    c1, c2, c3, c4 = st.columns(4)
    with c1:
        st.metric(label="Total Sales", value=f"${total_sales:,.2f}")
    with c2:
        st.metric(label="Total Orders", value=f"{total_orders:,}")
    with c3:
        st.metric(label="Avg. Order Value", value=f"${avg_order_value:,.2f}")
    with c4:
        st.metric(label="Total Customers", value=f"{total_customers:,}")

st.markdown("<div style='height: 18px;'></div>", unsafe_allow_html=True)

with st.container():
    st.markdown("<p class='section-title'>📅 Sales Over Time</p>", unsafe_allow_html=True)
    daily_sales = filtered_df.groupby("Date", as_index=False)["Sales"].sum()
    fig = px.line(
        daily_sales,
        x="Date",
        y="Sales",
        title="",
        labels={"Sales": "Total Sales", "Date": "Date"},
    )
    fig.update_layout(
        hovermode="x unified",
        margin=dict(l=40, r=30, t=30, b=40),
        paper_bgcolor="rgba(0,0,0,0)",
        plot_bgcolor="rgba(0,0,0,0)",
    )
    fig.update_xaxes(showgrid=True, gridwidth=1, gridcolor="#f0f0f0")
    fig.update_yaxes(showgrid=True, gridwidth=1, gridcolor="#f0f0f0")
    st.plotly_chart(fig, use_container_width=True)

st.markdown("<div style='height: 8px;'></div>", unsafe_allow_html=True)

with st.container():
    col_left, col_right = st.columns(2)

    with col_left:
        st.markdown("<p class='section-title'>📦 Sales by Product</p>", unsafe_allow_html=True)
        product_sales = filtered_df.groupby("Product", as_index=False)["Sales"].sum()
        product_sales = product_sales.sort_values("Sales", ascending=False)
        fig_bar = px.bar(
            product_sales,
            x="Product",
            y="Sales",
            title="",
            labels={"Sales": "Total Sales", "Product": "Product"},
            color="Product",
        )
        fig_bar.update_layout(
            showlegend=False,
            margin=dict(l=40, r=30, t=30, b=40),
            paper_bgcolor="rgba(0,0,0,0)",
            plot_bgcolor="rgba(0,0,0,0)",
        )
        fig_bar.update_xaxes(showgrid=False)
        fig_bar.update_yaxes(showgrid=True, gridwidth=1, gridcolor="#f0f0f0")
        st.plotly_chart(fig_bar, use_container_width=True)

    with col_right:
        st.markdown("<p class='section-title'>🌍 Sales by Region</p>", unsafe_allow_html=True)
        region_sales = filtered_df.groupby("Region", as_index=False)["Sales"].sum()
        fig_pie = px.pie(
            region_sales,
            names="Region",
            values="Sales",
            title="",
            hole=0.45,
        )
        fig_pie.update_layout(
            margin=dict(l=40, r=30, t=30, b=40),
            paper_bgcolor="rgba(0,0,0,0)",
            plot_bgcolor="rgba(0,0,0,0)",
            showlegend=True,
            legend=dict(orientation="h", yanchor="bottom", y=-0.15, xanchor="center", x=0.5),
        )
        st.plotly_chart(fig_pie, use_container_width=True)

st.markdown("<div style='height: 8px;'></div>", unsafe_allow_html=True)

with st.container():
    st.markdown("<p class='section-title'>🏆 Top 10 Customers</p>", unsafe_allow_html=True)
    top_customers = (
        filtered_df.groupby("Customer", as_index=False)["Sales"]
        .sum()
        .sort_values("Sales", ascending=False)
        .head(10)
        .reset_index(drop=True)
    )
    top_customers.index = top_customers.index + 1
    top_customers.columns = ["Customer Name", "Total Sales"]
    st.dataframe(top_customers, use_container_width=True, hide_index=True)
