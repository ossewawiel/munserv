# What to do in a data breach

**Draft. The lawyer has not read this page.** `LAWYER` marks a point that the lawyer must answer, and `RESPONSIBLE PARTY` one that the pod's owner must settle. Settle both before a pod holds the data of real residents.

Open this page when somebody who may not see personal data has seen it, or may have. Go from top to bottom. When you are not sure whether it is a breach, start with step 1 and let step 4 decide.

## Who does what

| Role | Does | Name and phone |
|---|---|---|
| Operator, the person who runs the server | Steps 1, 2, 3 and 6 | `RESPONSIBLE PARTY`: open |
| Responsible party, the pod's owner | Decides in step 4 | `RESPONSIBLE PARTY`: open |
| Information officer | Step 5: tells the regulator. Reads the notice of step 6 | `RESPONSIBLE PARTY`: open |

Write down from the first minute what you do and at what time. Step 7 needs it.

## Before you type a command
The commands need `psql` and `pg_dump`, and the address of the database in `DB`. A password does not belong in it: `psql` asks for one.

```bash
export DB='postgresql://munserv@<host>:<port>/<database>'
umask 077                          # new files can be read by you alone
mkdir -p ~/breach && cd ~/breach
```

## 1. Stop the leak
1. Stop the backend, so that nobody gets in or out through it. Do not delete or restart anything else yet. How to stop it on the pod's server is an open field until the server is chosen (M5).
2. Do step 2 now, before you change anything.
3. Change every key that may have leaked. When you do not know which, change all of them. The variables stand in `infrastructure/CLAUDE.md`.

| Key | How | What it ends |
|---|---|---|
| `JWT_SECRET` | `openssl rand -base64 48`, then put it in the settings of the backend | Every login of members and administrators. It works from story B16 (#395) on. Before that story the variable has no effect |
| `DB_PASSWORD` | `psql "$DB" -c '\password munserv'`, then the same value in the settings. `psql` asks for it twice, and it stands in no log | Access to the database with the old password |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY` | Make a new pair at the photo store, then remove the old one | Access to the photos with the old keys |
| `SMTP_PASSWORD` | At the mail provider | Sending mail in the pod's name |
| `SUPER_USER_PASSWORD` | In the settings, when the super user is on | The way in for support |

4. Start the backend again only when the hole is closed.

## 2. Keep the evidence
Copy first and look afterwards. A restart can empty a log, and a restore overwrites the database.

```bash
pg_dump "$DB" --format=custom --file=evidence.dump                 # the whole database, as it is now
psql "$DB" -c "\copy (select * from audit_logs order by created_at) to 'audit.csv' csv header"
sha256sum evidence.dump audit.csv > checksums.txt                   # shows later that nobody changed them
```

Copy the logs of the backend, the web server and the photo store too. Where they are is an open field until M5. These files hold personal data themselves. Keep them on one machine, and delete them when the responsible party says that the case is closed.

## 3. Find out what and who
- **What does the pod hold?** [`domain/personal-data.md`](../../domain/personal-data.md) lists it. Most of it stands in `members`: name, email, phone, address and the place of registration. `admins` holds the same about administrators, without the place. Reports, notes and photos can show more.
- **Did it leak at a company outside the pod?** Look at [the processors](processors.md), and ask that company what happened.
- **Which part?** One sector, one member or everybody. The audit log shows logins of the super user and support access. It does not show every read of every record, so a gap in it proves nothing.
- **Were passwords or keys among it?** The pod keeps passwords as hashes only. A database that leaked still calls for new passwords.

```bash
# How many people a pod knows, for each sector and status
psql "$DB" -c "select s.name, m.status, count(*) from members m join sectors s on s.id = m.sector_id group by 1, 2 order by 1, 2"
```

## 4. Decide
The responsible party decides with the information officer whether to tell the regulator and the members, and writes down why. POPIA section 22 asks for both when there are reasonable grounds to believe that somebody who is not allowed to has seen or taken personal data.

- `LAWYER` From when on does something count? An example to answer: a photo that a stranger could have opened, and nobody knows whether one did.
- `LAWYER` Section 22 says "as soon as reasonably possible" after the discovery. What does that mean for a small pod?
- `LAWYER` When may the notice to the members wait?

## 5. Tell the regulator
The Information Regulator takes the notice through its **eServices portal**: <https://eservices.inforegulator.org.za>. It no longer takes one by email.

- `RESPONSIBLE PARTY` The information officer must be registered with the regulator, and an account on the portal must work, **before** the first pilot. Do not leave this for the day itself.
- The regulator says that every breach must be reported there, however small the risk seems.
- Have ready: when it happened and when it was found, what leaked, how many people, what was done, and whether the members have been told.

## 6. Tell the members
Each member gets one email at the address the pod knows. Section 22 wants the notice in writing, and names email as one of the ways.

```bash
# Everybody with an account
psql "$DB" -c "\copy (select email from members where status in ('active','suspended') and email not like '%@erased.invalid') to 'recipients.csv' csv"
# Only one sector. First find its id: psql "$DB" -c "select id, name from sectors"
psql "$DB" -c "\copy (select email from members where sector_id = '<sector id>' and status in ('active','suspended') and email not like '%@erased.invalid') to 'recipients.csv' csv"
# People who still wait for approval. Their data is in the pod too
psql "$DB" -c "\copy (select email from members where status = 'pending_approval') to 'recipients-waiting.csv' csv"
# Administrators, when their data leaked as well
psql "$DB" -c "\copy (select email from admins where deleted_at is null) to 'recipients-admins.csv' csv"
wc -l recipients*.csv                                               # compare with the numbers of step 3
```

- Send from the account at the mail provider, not from the app. Send one email to each address, or hide the addresses from each other. A list of all members in the "To" line is a second breach.
- The lists stay on this machine. After the last email, delete them: `shred -u recipients*.csv`.
- An address that bounces: `LAWYER` is a notice in the app or on the portal enough?

## 7. Write down what happened
One page, for the responsible party: what happened, when, how it was found, who was told and when, what was changed, and what will stop it from happening again. Open an issue for each change to the software. GitHub is public: write there no name, no address and nothing that helps an attacker.

## The two notices, as drafts
`LAWYER` Read both. Section 22 wants enough in the notice for people to protect themselves: what it can lead to, what the pod does about it, what they can do, and who did it, when that is known.

### To the regulator
> On [date] we found that [what happened]. It began on [date, or "we do not know yet"].
> The data is [kinds of data] of [number] people in [place].
> We have [what was done]. We will [what comes next].
> The members [were told on date / will be told on date].
> Contact: [information officer, email, phone].

### To the members
> **Subject: Your data at [pod name]**
>
> Dear member,
>
> On [date] we found that [what happened, in one plain sentence]. The data was [kinds of data]. It can be yours.
>
> **What this can mean:** [for example: somebody could send you a false message in our name].
> **What we have done:** [for example: closed the hole and logged everybody out].
> **What you can do:** choose a new password in the app, and change it everywhere else you use the same one. Do not give a code or a password to anybody who calls you about this.
> [Who did it, when that is known.]
>
> We have told the Information Regulator. You can reach us at [email, phone].
>
> [Name], [pod name]

## Where the facts come from
Read on 2026-12-25: section 22 at <https://popia.co.za/section-22-notification-of-security-compromises/>, and the regulator's own pages, <https://inforegulator.org.za/popia/> and its portal. Read them again when you use this page; rules change.
