-- A merchant may sign a collection with a wrong number. With numbers in order, that hold could be
-- made later, and whoever copied the request could then close it. 9007199254740991 is the largest
-- whole number that every JSON reader keeps exact.
ALTER TABLE hold ALTER COLUMN id DROP IDENTITY;
ALTER TABLE hold ALTER COLUMN id SET DEFAULT random(1, 9007199254740991);
