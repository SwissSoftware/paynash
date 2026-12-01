# app-business-connection Specification

## Purpose

Lets the same store app connect to the hosted installation of any business by its business code, and keeps app builds for on-site installations working with a fixed address.

## Requirements

### Requirement: Business code at first start
A store build of the Android or iOS app SHALL ask for the business code before the login screen as long as no business is chosen. The code SHALL be accepted case-insensitively and with surrounding spaces removed.

#### Scenario: First start
- **WHEN** a waiter opens the newly installed store app
- **THEN** the app asks for the business code and does not show the login screen yet

#### Scenario: Code typed with capitals
- **WHEN** the user enters " Baeren "
- **THEN** the app uses the code `baeren`

### Requirement: Confirm the business before connecting
Before saving a business code, the app SHALL fetch the business name of that code and ask the user to confirm it. An unknown code, a suspended business or a missing connection SHALL be reported with a message, and no business SHALL be saved.

#### Scenario: Correct code
- **WHEN** the user enters `baeren` and confirms "Restaurant Bären"
- **THEN** the app saves the business and shows the login screen with "Restaurant Bären"

#### Scenario: Unknown code
- **WHEN** the user enters a code that belongs to no business
- **THEN** the app shows "Business code not found" and keeps asking for the code

#### Scenario: No internet
- **WHEN** the user enters a code while the device has no connection
- **THEN** the app shows that there is no connection, saves nothing, and lets the user try again

### Requirement: Remember the business
The app SHALL keep the chosen business across app restarts and SHALL connect to it without asking again.

#### Scenario: Restart
- **WHEN** a waiter closes and reopens the app after choosing `baeren`
- **THEN** the app connects to `baeren` and shows the login screen or the kept session

### Requirement: Change the business
The login screen SHALL show the name of the chosen business and SHALL offer to change the business. Changing the business SHALL end the current session on the device and ask for a new code.

#### Scenario: Change business
- **WHEN** a user taps "Change business" on the login screen of `baeren` and enters `sonne`
- **THEN** the app no longer has a session for `baeren`, and after confirming, the login screen shows the name of `sonne`

### Requirement: Fixed address builds and web
An app build with a fixed backend address SHALL connect only to that address and SHALL NOT ask for a business code. The web app SHALL use the installation it was opened from and SHALL NOT ask for a business code.

#### Scenario: On-site build
- **WHEN** a waiter opens an app built with the address `https://pos.local/api`
- **THEN** the app shows the login screen of that installation without asking for a code

#### Scenario: Web app on a subdomain
- **WHEN** a user opens `https://baeren.<domain>/` in a browser
- **THEN** the login screen of `baeren` appears without a code prompt
