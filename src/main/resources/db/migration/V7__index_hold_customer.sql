-- Every payment and hold would otherwise read the holds of all customers.
CREATE INDEX hold_customer_idx ON hold (customer_id);
