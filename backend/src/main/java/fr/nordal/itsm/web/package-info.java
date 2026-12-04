/**
 * HTTP conventions shared by every endpoint (ADR-008): one error format, Problem Details with a
 * stable code. Lightweight technical module (ADR-006).
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"shared"})
package fr.nordal.itsm.web;
