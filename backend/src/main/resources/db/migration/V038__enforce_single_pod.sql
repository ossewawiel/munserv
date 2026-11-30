-- V038__enforce_single_pod.sql
-- Description: A deployment holds exactly one pod (ADR 008); refuse a second pods row
-- Author: Claude
-- Date: 2026-11-30
-- Rollback: DROP INDEX uq_pods_single_pod;

CREATE UNIQUE INDEX uq_pods_single_pod ON pods ((true));
