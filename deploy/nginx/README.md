# Production Nginx

These files target the production host running Ubuntu 24.04 and Nginx.

## Access log

Back up `/etc/nginx/nginx.conf`, then replace the existing global
`access_log /var/log/nginx/access.log;` directive with the contents of
`moru-access-log.conf`. Keep the directives inside the `http` block and before
the virtual host includes.

The format records only the timestamp, application response request ID, HTTP
status, and request duration. It intentionally excludes client IPs, request
paths and query strings, headers, request bodies, referrers, and user agents.

## Rotation

`logrotate-moru-nginx` is the version-controlled copy of
`/etc/logrotate.d/nginx`. It rotates logs daily, retains 14 rotations, and
compresses old files. The production host already has an equivalent Ubuntu
configuration, so replace it only when the server configuration differs.

## Verification

```bash
sudo nginx -t
sudo systemctl reload nginx
sudo logrotate -d /etc/logrotate.d/nginx
systemctl status logrotate.timer --no-pager
```

After the application with `X-Request-ID` response support is deployed, make a
health request and verify the access log:

```bash
curl -i -H "X-Request-ID: nginx-privacy-test" https://moru-api.duckdns.org/health
sudo tail -n 5 /var/log/nginx/access.log
```

## Swagger access

Nginx prompts for a Swagger account on the production HTTPS host. The rule
covers Swagger UI assets and OpenAPI documents in both JSON and YAML. Use the
app's Bearer JWT in Swagger's **Authorize** dialog when an API requires it.

Create the password file on the Ubuntu host. `htpasswd` is provided by
`apache2-utils`. It prompts for the password and stores a bcrypt hash. Omit
`-c` to update an existing account or add another account.

```bash
sudo htpasswd -cB -C 10 /etc/nginx/moru-swagger.htpasswd moru-api
sudo chown root:www-data /etc/nginx/moru-swagger.htpasswd
sudo chmod 0640 /etc/nginx/moru-swagger.htpasswd
```

Install `moru-swagger-auth.conf` in `/etc/nginx/conf.d/` and back up the active
HTTPS virtual host configuration. Add these directives to its `server` block.

```nginx
auth_basic $moru_swagger_realm;
auth_basic_user_file /etc/nginx/moru-swagger.htpasswd;
```

Add the following alongside the existing `proxy_set_header` directives in the
application proxy location. Nginx consumes the browser's Basic credentials and
continues to forward Bearer JWTs to the app.

```nginx
proxy_set_header Authorization $moru_upstream_authorization;
```

Run `sudo nginx -t` before `sudo systemctl reload nginx`. Confirm that
`/health` returns 200 without credentials. `/swagger-ui/index.html` and
`/v3/api-docs` should return 401 without credentials and 200 with valid
credentials. `/v3/api-docs.yaml` should also challenge for Basic credentials.
Spring still checks authorization for the YAML endpoint. To check with `curl`,
pass `--user moru-api` and enter the password when prompted.
