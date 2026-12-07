ifneq (,$(wildcard ./.env))
	include .env
	export
endif

SHELL := /usr/bin/env bash
MVN := $(shell if [ -x ./mvnw ]; then echo ./mvnw; else echo mvn; fi)
COMPOSE := docker compose
APP_URL := http://localhost:$(or $(APP_PORT),8080)

.PHONY: help env up up-monitoring down clean logs smoke lint format test-unit test-concurrency \
        db-views seed-small seed-full bench-baseline bench-apply-indexes bench-optimized \
        capture-deadlocks load-smoke load-read load-burst

help:
	@echo "Multi-Branch Core LAB 1 - Standard Commands"
	@echo "  make env                 Create .env from .env.example if missing"
	@echo "  make up                  Start SQL Server, Redis, and Spring Boot app"
	@echo "  make up-monitoring       Start core stack + Prometheus & Grafana"
	@echo "  make smoke               Verify /actuator/health and /api/v1/health/smoke"
	@echo "  make down                Stop containers (preserve DB volume)"
	@echo "  make clean               Stop containers and remove all volumes"
	@echo "  make lint / format       Run Spotless + Checkstyle / auto-format Java"
	@echo "  make test-unit           Run fast unit tests (*Test.java)"
	@echo "  make test-concurrency    Run Testcontainers integration/concurrency tests (*IT.java)"
	@echo "  make bench-baseline      Reset non-clustered indexes and benchmark Q1-Q4"
	@echo "  make bench-apply-indexes Apply tuned Composite/Covering/Filtered indexes"
	@echo "  make bench-optimized     Benchmark Q1-Q4 after indexing"
	@echo "  make capture-deadlocks   Export recent SQL Server XML deadlock graphs"
	@echo "  make load-smoke          Run k6 smoke test against /api/v1/health/smoke"
	@echo "  make load-read           Run k6 Read-Heavy (80/20) load test"
	@echo "  make load-burst          Run k6 Burst Booking (200-500 VUs) load test"

env:
	@if [ ! -f .env ]; then cp .env.example .env && echo "Created .env from .env.example"; else echo ".env already exists"; fi

up: env
	$(COMPOSE) up -d --build
	@echo "Waiting for application healthcheck at $(APP_URL)/actuator/health ..."
	@for i in $$(seq 1 30); do \
		if curl -fsS "$(APP_URL)/actuator/health" | grep -q '"status":"UP"'; then \
			echo "Core stack is UP!"; \
			exit 0; \
		fi; \
		sleep 2; \
	done; \
	echo "Timed out waiting for app healthcheck. Check 'make logs'."; \
	exit 1

up-monitoring: env
	$(COMPOSE) --profile monitoring up -d --build

down:
	$(COMPOSE) --profile monitoring --profile loadtest down

clean:
	$(COMPOSE) --profile monitoring --profile loadtest down -v

logs:
	$(COMPOSE) logs -f --tail=100

smoke:
	@echo "--- GET $(APP_URL)/actuator/health ---"
	@curl -fsS "$(APP_URL)/actuator/health" | jq .
	@echo "--- GET $(APP_URL)/api/v1/health/smoke ---"
	@curl -fsS "$(APP_URL)/api/v1/health/smoke" | jq .

lint:
	$(MVN) -B spotless:check checkstyle:check

format:
	$(MVN) -B spotless:apply

test-unit:
	$(MVN) -B test

test-concurrency:
	$(MVN) -B verify -DskipUnitTests

db-views:
	docker exec lab1-mssql /opt/mssql-tools18/bin/sqlcmd \
		-S localhost -U sa -P "$(MSSQL_SA_PASSWORD)" -d "$(MSSQL_DB_NAME)" -C -b \
		-v READONLY_USER="$(MSSQL_READONLY_USER)" \
		-i /workspace/sql/views/readonly_views_lab3.sql

seed-small:
	@echo "[seed] SMALL deterministic seeder (~100k rows) will be implemented in Phase 1."

seed-full:
	@echo "[seed] FULL deterministic seeder (~4.8M rows via SQLServerBulkCopy) will be implemented in Phase 1."

bench-baseline:
	docker exec lab1-mssql /opt/mssql-tools18/bin/sqlcmd \
		-S localhost -U sa -P "$(MSSQL_SA_PASSWORD)" -d "$(MSSQL_DB_NAME)" -C -b \
		-i /workspace/sql/optimizations/01_drop_nonclustered_indexes.sql
	chmod +x scripts/bench/run_query_benchmark.sh
	./scripts/bench/run_query_benchmark.sh baseline cold

bench-apply-indexes:
	docker exec lab1-mssql /opt/mssql-tools18/bin/sqlcmd \
		-S localhost -U sa -P "$(MSSQL_SA_PASSWORD)" -d "$(MSSQL_DB_NAME)" -C -b \
		-i /workspace/sql/optimizations/02_apply_tuned_indexes.sql

bench-optimized:
	chmod +x scripts/bench/run_query_benchmark.sh
	./scripts/bench/run_query_benchmark.sh optimized cold

capture-deadlocks:
	chmod +x scripts/bench/capture_deadlock_graph.sh
	./scripts/bench/capture_deadlock_graph.sh

load-smoke:
	$(COMPOSE) --profile loadtest run --rm k6 run /scripts/smoke_health.js

load-read:
	$(COMPOSE) --profile loadtest run --rm k6 run \
		--summary-export=/results/read_heavy_summary.json \
		/scripts/read_heavy.js

load-burst:
	$(COMPOSE) --profile loadtest run --rm k6 run \
		--summary-export=/results/burst_booking_summary.json \
		/scripts/burst_booking.js
