# The demo from anywhere: a private way in

> **Not for use yet.** Since 2026-12-28 the demo runs on the owner's Windows PC. The commands below are for the laptop, which is out of use. #717 replaces them.

A phone outside the home reaches the showcase through Cloudflare. The laptop calls out to Cloudflare, so no port opens on the router. Only people whose email address you list can join, and they reach three ports of the showcase and nothing else.

Read on Cloudflare's pages on 2026-12-25. The names of buttons change now and then; the order does not. The free plan costs nothing and holds 50 people. Signing up still asks for payment details: Cloudflare says that on the free plan "this step is still needed but you will not be charged".

## How it fits together
| Part | What it does |
|---|---|
| `showcase.munserv.internal` | The showcase's private name. It exists only for phones that joined. `.internal` is kept for private use, so nobody can buy it |
| Tunnel (`munserv-tunnel`) | The laptop's line to Cloudflare |
| Door (`munserv-tunnel-door`) | What the name leads to. It passes on 4000 (site), 8090 (backend) and 8027 (mail). The console, the database and the development stack are not reachable through it |
| Cloudflare One, an app | The phone's side of the line |

## 1. In a browser, on another machine
1. Sign up at <https://dash.cloudflare.com/sign-up/teams> and turn on **two-factor authentication** for the account. Whoever holds this login can add a route that goes past the door to the rest of the laptop, so it needs more than a password.
2. Open Zero Trust and choose the free plan. It asks for a **team name**. Write it down: each phone needs it. Do not put it in the repository.
3. **How people log in.** Zero Trust > Integrations > Identity providers > Add new identity provider > **One-time PIN**. A person then gets a code by email and needs no password.
4. **Who may join.** Zero Trust > Team & Resources > Devices > Device profiles > Management. Under Device enrollment permissions, choose Manage. Add a policy with the rule Include, **Emails**, and list each address. Never use "Everyone". Under Login methods, choose One-time PIN, and save.
5. **Let phones use private names.** Traffic controls > Traffic settings > Proxy and inspection: turn on "Allow Secure Web Gateway to proxy traffic", with TCP and UDP.
6. **What goes through the line.** Zero Trust > Team & Resources > Devices > Device profiles > General profiles, open the default profile and choose Configure.
   - Under Split Tunnels choose **Include IPs and Domains**, then Manage, and add `172.64.128.0/20` and `2606:4700:0cf1:4000::/64`. A phone's other traffic then stays outside Cloudflare. Its name lookups do go through Cloudflare while the app is on.
   - Under Local Domain Fallback choose Manage and delete the entry `internal`.
7. **The tunnel.** Networking > Tunnels: create a tunnel named `munserv-demo`. The page shows an install command. Do not run it. Copy only the long code in it, which starts with `eyJ`. That code is the **token**, and it is a password.
   Leave the page open. The last step in the browser comes after the laptop's part.

## 2. On the laptop
First bring the checkout and the console up to date. The restart also stops the eyeball services.
```bash
# the newest code of the console and of docker compose
cd ~/Work/munserv && git switch master && git pull --ff-only
# the console reads its code only when it starts
systemctl --user restart munserv-console
```
Then paste this block. It waits for the token: paste that, and press Enter. Nothing appears while you paste.
```bash
{
# a folder that only you can open
install -d -m 700 ~/.config/munserv
# the token, readable only for you
printf 'Token: '; read -rs TOKEN; echo; ( umask 077; printf %s "$TOKEN" > ~/.config/munserv/tunnel-token ); unset TOKEN
# the name that the showcase uses in its links and in the app
echo showcase.munserv.internal > ~/.config/munserv/showcase-host
# the tunnel and the door
cd ~/Work/munserv/infrastructure/docker && TUNNEL_UID=$(id -u) TUNNEL_GID=$(id -g) docker compose --profile tunnel up -d tunnel
}
```
Then, in the TUI (`./tui.sh`), press these keys, and wait each time until it is done: `e` stop, `u` update, `b` build, `d` start. The build now also makes the app for that name. When the build log says `app: skipped`, the reason stands behind it.

After the laptop has been off, start the tunnel again:
```bash
# the tunnel and the door
cd ~/Work/munserv/infrastructure/docker && TUNNEL_UID=$(id -u) TUNNEL_GID=$(id -g) docker compose --profile tunnel up -d tunnel
```

## 3. In the browser again: the name
Open the tunnel, then Routes > Add route > Private hostname. Enter `showcase.munserv.internal`, choose "Only this hostname", and save. Add no other route: a route for an address range goes past the door.

## 4. Check it from the laptop
```bash
# the line to Cloudflare: look for "Registered tunnel connection"
docker logs munserv-tunnel 2>&1 | grep -i "registered\|error" | tail -5
# the name and the door: this prints {"status":"UP"}
docker exec munserv-tunnel-door wget -T 5 -qO- http://showcase.munserv.internal:8090/actuator/health/liveness
# the mail page: this must say "401 Unauthorized", because it asks for the password
docker exec munserv-tunnel-door wget -T 5 -qO- http://showcase.munserv.internal:8027
# the console must be out of reach: this must say "Connection refused"
docker exec munserv-tunnel-door wget -T 5 -qO- http://showcase.munserv.internal:3999
```
Does the second command time out while the showcase runs? Then the laptop's firewall stops the door:
```bash
# lets the door, and only the door's network, reach the showcase's two ports
sudo ufw allow from 172.30.90.0/24 to any port 4000,8090 proto tcp
```

## 5. On each phone
1. Install Cloudflare's app from Google Play, version 2.4.2 or later. Cloudflare's pages call it both "Cloudflare One Agent" and "Cloudflare One Client". It is not "1.1.1.1".
2. Open it, choose Next, accept the privacy policy and enter the team name. Enter your email address, and then the code that arrives.
3. Choose Install VPN Profile, then OK. Switch the app on.
4. Turn Wi-Fi off, so that the phone is really outside. Open `http://showcase.munserv.internal:4000` in the browser.
5. Open `http://showcase.munserv.internal:4000/munserv-demo.apk` and install it. Android asks once whether the browser may install apps.
6. In the app, log in as a demo member and report an issue. This is exit M5-1.
7. For yourself only: open `http://showcase.munserv.internal:8027`. It shows every email that the showcase sent. The name and the password stand in the TUI, on the line `Demo mail`; press `f` there when it does not show them yet. This is exit M5-3.

The site shows no photos on a phone yet: until #408 is built, the backend links to them as `localhost`. The app shows them, because it changes such links itself.

## Let a person out again
Do both, in this order. The first alone keeps a joined phone in; the second alone lets the person join again.
1. Take the address out of the policy (part 1, step 4).
2. Zero Trust > Team & Resources > Devices, choose the device, View details, **Revoke access**.

Cloudflare's pages do not say how fast a phone loses its connection. To be sure at once, turn the tunnel off.

## Turn it off
```bash
# nobody reaches the showcase from outside from now on
cd ~/Work/munserv/infrastructure/docker && docker compose --profile tunnel stop tunnel tunnel-door
# a new password for the mail page: the next start of the showcase makes one
rm ~/.config/munserv/mailpit-demo.auth && docker rm -f munserv-mail-demo
# only when the demo is over for good: back to links for the home network, after the next build and start
rm ~/.config/munserv/showcase-host
```
Has the token leaked? Turn the tunnel off, delete the tunnel in the dashboard and make a new one. The old token is then worth nothing.

## Not tried yet
Nobody had a Cloudflare account when this was written. Tried without one: the door, its ports, the refused ports and the token file. The first real run must show the rest: that Cloudflare's end finds the name through the door, that plain HTTP works on its ports, and that the phone's browser takes the app (the site sends it without a content type). Write here what you saw, with the date.
