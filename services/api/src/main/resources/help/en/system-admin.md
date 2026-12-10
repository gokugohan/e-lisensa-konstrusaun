# System administrator

This guide is for the person who runs e-Lisensa at MOP: user accounts and roles, the holiday calendar, the audit log and the health of the system. You have no access to the content of applications or enforcement cases, and you do not change the legal settings (the legal administrator does).

> Every change you make is recorded in the audit log with your username, the time and your reason. Passwords are never stored by e-Lisensa and never written to the log.

After you log in you start on **System status**.

## 1. System status

**System status** shows whether each service e-Lisensa depends on is answering: the **database**, the **document store**, the **virus scanner** and the **sign-in service (Keycloak)**. It refreshes every 30 seconds; choose **Refresh** to check now.

Below are four numbers:

| Number | What it means | What to do |
|---|---|---|
| SMS / email waiting | notices waiting for an SMS or email provider | normal until MOP chooses a provider; in-app notices work |
| Failed background jobs | automatic steps (deadline timers, sweeps) that failed | above zero: report it to the technical team the same day |
| Applications submitted | all non-draft applications | for information |
| Enforcement cases | all stop-order cases | for information |

## 2. Users and roles

1. Open **Users & roles**. Search by name, username or email.
2. Choose **New user**, fill in the first name, last name and username (lower-case letters, digits, dot, hyphen; for example `maria.soares`). Email is optional.
3. Tick the roles. Give each person only what their job needs:
   - **MOP staff**: technician / inspector, head of service, Director-General;
   - **Consulted bodies**: one role per body (ANLA, fire service, EDTL, BTL, Civil Protection);
   - **Public**: applicant;
   - **Administration**: legal administrator, system administrator.
4. Choose **Create user**. A **temporary password** appears **once**. Copy it and hand it over safely (in person or by phone, never in the same email as the username). The person must choose their own password the first time they log in.

To change an existing account, choose the person in the list. On the right you can:

- change the **roles** and choose **Save roles**;
- **Reset password**: a new temporary password appears once; the old one stops working;
- **Disable** the account, with a reason (for example, the person left MOP). They are signed out at once and can no longer log in. **Enable** brings the account back.

> You cannot remove your own system-administrator role or disable your own account, so administration is never left without anyone.

## 3. Holiday calendar

Every deadline in e-Lisensa counts working days (Decree-Law 9/2022, art. 54), so the public holidays must be right.

- Choose a year at the top to see its holidays. **Estimated** dates are religious holidays whose day the Government announces each year.
- When the Government announces the date, choose **Confirm** and give the source (for example, the resolution number).
- To add a holiday (for example, a day declared by the Government), choose **Add holiday**, give the date, the name and the source.
- **Remove** takes out a future holiday, with a reason.

> Past dates cannot be added or removed: that would silently move deadlines that already ran out. A new holiday moves every running deadline that crosses it, from that day on.

## 4. Audit log

**Audit log** shows every recorded action in one place, newest first: licensing cases, enforcement, changes of the legal settings and administration.

- Filter by **source** (licensing, enforcement, settings, administration), by **date**, or search a reference, an action or a note.
- **Export CSV** downloads what the filters show (up to 1,000 rows), in the language you are using, for an inspection or an audit request.

## 5. General settings

**General settings** holds what everyone sees: the **application name**, the **organisation line** under it (leave it empty for the translated default), and the **support email and phone** shown in the footer of the public pages. Choose **Save settings**.

The **logo** appears in the header, the footer, the browser tab and the installed phone app. Choose **Upload logo** (PNG or JPEG, up to 1 MB); it is resized to 512 px and loses any hidden data in the file. **Back to the default logo** restores the original. Official documents (licences, notices) never carry a logo.

## Good practice

- Review the list of users every quarter: disable people who left, remove roles people no longer need.
- Keep at least two system administrators, so one absence never blocks the service.
- Never share your own account. Every action carries your name.
