CREATE TABLE technicians (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(200) NOT NULL,
    email VARCHAR(320) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE work_orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_work_orders_status CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'))
);

CREATE TABLE work_order_assignments (
    work_order_id UUID NOT NULL,
    technician_id UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    assigned_by VARCHAR(200) NOT NULL,
    CONSTRAINT pk_work_order_assignments PRIMARY KEY (work_order_id, technician_id),
    CONSTRAINT fk_work_order_assignments_work_order FOREIGN KEY (work_order_id) REFERENCES work_orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_work_order_assignments_technician FOREIGN KEY (technician_id) REFERENCES technicians (id)
);

CREATE TABLE work_order_changes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    work_order_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    old_value TEXT,
    new_value TEXT,
    actor VARCHAR(200) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_work_order_changes_work_order FOREIGN KEY (work_order_id) REFERENCES work_orders (id) ON DELETE CASCADE,
    CONSTRAINT ck_work_order_changes_action CHECK (action IN ('CREATED', 'TECHNICIAN_ASSIGNED', 'TECHNICIAN_REMOVED', 'STATUS_CHANGED', 'DETAILS_UPDATED'))
);

CREATE INDEX idx_work_orders_status ON work_orders (status);
CREATE INDEX idx_work_orders_created_at ON work_orders (created_at DESC);
CREATE UNIQUE INDEX idx_technicians_email ON technicians (lower(email));
CREATE INDEX idx_work_order_assignments_technician_id ON work_order_assignments (technician_id);
CREATE INDEX idx_work_order_changes_work_order_id_occurred_at ON work_order_changes (work_order_id, occurred_at DESC);
