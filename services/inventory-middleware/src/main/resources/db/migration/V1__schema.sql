-- Bandeja de entrada del middleware: deduplicación por event_id y control de reintentos.
CREATE TABLE inbound_events (
    event_id        UUID PRIMARY KEY,
    merchant_id     BIGINT        NOT NULL,
    sku             VARCHAR(60)   NOT NULL,
    event_type      VARCHAR(40)   NOT NULL,
    stock_version   BIGINT        NOT NULL,
    payload         VARCHAR(4000) NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    attempts        INTEGER       NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE,
    last_error      VARCHAR(1000),
    ack_pending     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_inbound_status ON inbound_events (status, next_attempt_at);

-- Pedidos digitales ya reenviados a pos-api (idempotencia por external_order_id).
CREATE TABLE processed_orders (
    external_order_id VARCHAR(80)   PRIMARY KEY,
    merchant_id       BIGINT        NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    response          VARCHAR(2000) NOT NULL,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL
);
