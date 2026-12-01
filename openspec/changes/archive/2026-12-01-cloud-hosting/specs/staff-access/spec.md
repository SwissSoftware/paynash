# Spec Delta

## MODIFIED Requirements

### Requirement: Brute-force protection
The system SHALL temporarily lock an account after 5 consecutive failed login attempts and keep it locked for at least 5 minutes. In addition, the system SHALL reject all login attempts from a network address for at least 15 minutes after 20 failed login attempts from that address within 15 minutes, regardless of the accounts tried. Successful logins SHALL NOT count toward the address limit.

#### Scenario: Lockout after repeated failures
- **WHEN** 5 consecutive login attempts for one account fail
- **THEN** further attempts for that account are rejected for at least 5 minutes, even with the correct PIN

#### Scenario: Many accounts tried from one address
- **WHEN** 20 login attempts for different accounts fail from the same network address within 15 minutes
- **THEN** further login attempts from that address are rejected for at least 15 minutes, even with a correct username and PIN, and the response does not reveal whether the credentials were correct

#### Scenario: Other addresses unaffected
- **WHEN** logins from one network address are rejected because of the address limit
- **THEN** a waiter logging in from another network address with a correct username and PIN succeeds

#### Scenario: Successful logins do not count
- **WHEN** 30 waiters log in successfully from the restaurant's network address within 15 minutes
- **THEN** none of these logins is rejected by the address limit
