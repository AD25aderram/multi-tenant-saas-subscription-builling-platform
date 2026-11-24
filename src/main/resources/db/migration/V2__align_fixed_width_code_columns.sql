ALTER TABLE tenants
    ALTER COLUMN country TYPE varchar(2),
    ALTER COLUMN currency TYPE varchar(3);

ALTER TABLE plan_prices
    ALTER COLUMN currency TYPE varchar(3);

ALTER TABLE invoices
    ALTER COLUMN currency TYPE varchar(3);

ALTER TABLE payments
    ALTER COLUMN currency TYPE varchar(3);
