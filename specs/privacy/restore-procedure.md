# Erase again after a restore

**Draft.** `RESPONSIBLE PARTY` marks a point that the pod's owner must settle.

A backup still holds everybody who was erased after it was made. After a restore these people are back, with name and address, and their old password works. So the pod stays closed until each of them has been erased again.

This page starts where the restore of the database ends. It needs the erasure route of story B55 (#453).

## What must be settled first
- The logs must live outside the server that is restored. If both are lost, nobody knows who was erased. M5 decides where they live.
- `RESPONSIBLE PARTY` How long does a backup live? Until it is deleted, an erased person is still in it.

## Steps
Keep the portal and the app closed to everybody else until step 5.

```bash
export DB='postgresql://munserv@<host>:<port>/<database>'
export API='https://<address of the backend>/api/v1'
umask 077
```

**1. Find who was erased since the backup.** Every erasure writes one line, `Member erased: <id>`. It does not matter whether the member or an administrator did it; both are erased again. Take the logs from the moment the backup was made until now, or somewhat earlier: an id too many does no harm.

```bash
grep -rhoE 'Member erased: [0-9a-f-]{36}' <folder with the logs> | cut -d' ' -f3 | sort -u > erased.txt
wc -l erased.txt
```

**2. See who of them came back.** The route of step 4 asks for the full name, and the restored row holds it.

```bash
ids=$(sed "s/.*/'&'/" erased.txt | paste -sd,)
psql "$DB" -c "select id, first_name || ' ' || surname as full_name, status from members where id in ($ids) and status <> 'deleted'"
```

No rows: go to step 5. Somebody with the status `pending_approval` had not been approved when the backup was made. The route refuses them with `409`: reject the registration in the portal, which deletes the row.

**3. Log in as the pod chief**, who may erase in the whole pod. The commands ask for the email and the password, so neither ends up in the history of the shell.

```bash
read -rp 'Email: ' E; read -rsp 'Password: ' W; echo
TOKEN=$(E="$E" W="$W" python3 -c 'import json,os; print(json.dumps({"email": os.environ["E"], "password": os.environ["W"]}))' \
  | curl -s "$API/auth/admin/login" -H 'Content-Type: application/json' -d @- \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["tokens"]["accessToken"])'); unset W
```

**4. Erase each one again.** Every line must end in `204`. A login lasts 15 minutes; after a `401`, do step 3 and this step again. Whoever is erased already is not in the list a second time.

```bash
psql "$DB" -At -F $'\t' -c "select id, first_name || ' ' || surname from members where id in ($ids) and status in ('active','suspended')" |
while IFS=$'\t' read -r id name; do
  code=$(NAME="$name" python3 -c 'import json,os; print(json.dumps({"fullName": os.environ["NAME"]}))' \
    | curl -s -o /dev/null -w '%{http_code}' -X POST "$API/admin/members/$id/erasure" \
      -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d @-)
  echo "$id $code"
done
```

**5. Check, and open the pod again.** The number must be 0. Then delete the list: `shred -u erased.txt`.

```bash
psql "$DB" -c "select count(*) from members where id in ($ids) and status <> 'deleted'"
```

Write down when the backup was made, when it was restored, and how many people were erased again. No names.
