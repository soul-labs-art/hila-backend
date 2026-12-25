ALTER TABLE users ADD COLUMN tree_color VARCHAR(6)
    CHECK (tree_color IN ('YELLOW', 'PINK'));
