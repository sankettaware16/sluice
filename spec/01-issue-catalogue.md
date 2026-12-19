provenance: archive-listing

# 01 — Issue type index (IDs, names, severity, CWE only)

Source: resources/KnowledgeBase/Issues/*.html in the Community jar, metadata fields only. No description or remediation prose is reproduced.

| type id | name | typical severity | CWE |
|---|---|---|---|
| 00100100 | OS command injection | High | CWE-116,CWE-77,CWE-78 |
| 00100200 | SQL injection | High | CWE-116,CWE-89,CWE-94 |
| 00100210 | SQL injection (second order) | High | CWE-116,CWE-89,CWE-94 |
| 00100280 | ASP.NET tracing enabled | High | CWE-10,CWE-11 |
| 00100300 | File path traversal | High | CWE-22,CWE-23,CWE-35,CWE-36 |
| 00100400 | XML external entity injection | High | CWE-611 |
| 00100500 | LDAP injection | High | CWE-116,CWE-90 |
| 00100600 | XPath injection | High | CWE-116,CWE-159,CWE-643,CWE-94 |
| 00100700 | XML injection | Medium | CWE-116,CWE-159,CWE-611,CWE-776,CWE-91 |
| 00100800 | ASP.NET debugging enabled | Medium | CWE-11 |
| 00100850 | Broken access control | Information | CWE-284 |
| 00100900 | HTTP PUT method is enabled | High | CWE-650 |
| 00100a00 | Out-of-band resource load (HTTP) | High | CWE-610,CWE-918 |
| 00100b00 | File path manipulation | High | CWE-22,CWE-23,CWE-35,CWE-36 |
| 00100c00 | PHP code injection | High | CWE-116,CWE-159,CWE-94 |
| 00100d00 | Server-side JavaScript code injection | High | CWE-116,CWE-94,CWE-95 |
| 00100e00 | Perl code injection | High | CWE-116,CWE-94,CWE-95 |
| 00100f00 | Ruby code injection | High | CWE-116,CWE-94,CWE-95 |
| 00100f10 | Python code injection | High | CWE-116,CWE-94,CWE-95 |
| 00100f20 | Expression Language injection | High | CWE-116,CWE-159,CWE-917 |
| 00101000 | Unidentified code injection | High | CWE-116,CWE-94,CWE-95 |
| 00101080 | Server-side template injection | High | CWE-116,CWE-94,CWE-95 |
| 00101100 | SSI injection | High | CWE-116,CWE-159,CWE-96 |
| 00101200 | React Server Components remote code execution (React2Shell) | High | CWE-502 |
| 00200100 | Cross-site scripting (stored) | High | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200140 | HTTP request smuggling | High | CWE-444 |
| 00200141 | Client-side desync | High | CWE-444 |
| 00200180 | Web cache poisoning | High | CWE-436 |
| 00200200 | HTTP response header injection | High | CWE-113 |
| 00200300 | Cross-site scripting (reflected) | High | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200308 | Client-side template injection | High | CWE-116,CWE-159 |
| 00200310 | Cross-site scripting (DOM-based) | High | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200311 | Cross-site scripting (reflected DOM-based) | High | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200312 | Cross-site scripting (stored DOM-based) | High | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200316 | Client-side prototype pollution | Information | CWE-1321 |
| 00200320 | JavaScript injection (DOM-based) | High | CWE-116,CWE-94,CWE-95 |
| 00200321 | JavaScript injection (reflected DOM-based) | High | CWE-116,CWE-94,CWE-95 |
| 00200322 | JavaScript injection (stored DOM-based) | High | CWE-116,CWE-94,CWE-95 |
| 00200328 | Path-relative style sheet import | Information | CWE-16 |
| 00200330 | Client-side SQL injection (DOM-based) | High | CWE-116,CWE-159,CWE-89 |
| 00200331 | Client-side SQL injection (reflected DOM-based) | High | CWE-116,CWE-159,CWE-89 |
| 00200332 | Client-side SQL injection (stored DOM-based) | High | CWE-116,CWE-159,CWE-89 |
| 00200340 | WebSocket URL poisoning (DOM-based) | High | CWE-345,CWE-346,CWE-441 |
| 00200341 | WebSocket URL poisoning (reflected DOM-based) | High | CWE-345,CWE-346,CWE-441 |
| 00200342 | WebSocket URL poisoning (stored DOM-based) | High | CWE-345,CWE-346,CWE-441 |
| 00200350 | Local file path manipulation (DOM-based) | High | CWE-22,CWE-73 |
| 00200351 | Local file path manipulation (reflected DOM-based) | High | CWE-22,CWE-73 |
| 00200352 | Local file path manipulation (stored DOM-based) | High | CWE-22,CWE-73 |
| 00200360 | Client-side XPath injection (DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200361 | Client-side XPath injection (reflected DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200362 | Client-side XPath injection (stored DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200370 | Client-side JSON injection (DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200371 | Client-side JSON injection (reflected DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200372 | Client-side JSON injection (stored DOM-based) | Low | CWE-116,CWE-159,CWE-79 |
| 00200400 | Flash cross-domain policy | High | CWE-942 |
| 00200500 | Silverlight cross-domain policy | High | CWE-942 |
| 00200503 | Content security policy: allowlisted script resources | Information | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200504 | Content security policy: allows untrusted script execution | Information | CWE-116,CWE-159,CWE-79,CWE-80 |
| 00200505 | Content security policy: allows untrusted style execution | Information | CWE-116,CWE-159 |
| 00200506 | Content security policy: malformed syntax | Information |  |
| 00200507 | Content security policy: allows clickjacking | Information | CWE-1021,CWE-693 |
| 00200508 | Content security policy: allows form hijacking | Information | CWE-116 |
| 00200509 | Content security policy: not enforced | Information |  |
| 00200510 | GraphQL endpoint found | Information |  |
| 00200511 | GraphQL endpoint discovered | Information |  |
| 00200512 | GraphQL introspection enabled | Low | CWE-200 |
| 00200513 | GraphQL suggestions enabled | Low | CWE-200 |
| 00200514 | GraphQL content type not validated | Low | CWE-352 |
| 00200600 | Cross-origin resource sharing | Information | CWE-942 |
| 00200601 | Cross-origin resource sharing: arbitrary origin trusted | High | CWE-942 |
| 00200602 | Cross-origin resource sharing: unencrypted origin trusted | Low | CWE-942 |
| 00200603 | Cross-origin resource sharing: all subdomains trusted | Low | CWE-942 |
| 00200650 | Web cache deception | Medium |  |
| 00200700 | Cross-site request forgery | Medium | CWE-352 |
| 00200800 | SMTP header injection | Medium | CWE-159,CWE-93 |
| 00200900 | JWT signature not verified | High | CWE-345,CWE-347 |
| 00200901 | JWT none algorithm supported | High | CWE-345 |
| 00200902 | JWT self-signed JWK header supported | High |  |
| 00200903 | JWT weak HMAC secret | High |  |
| 00200904 | JWT arbitrary jku header supported | High |  |
| 00200905 | JWT arbitrary x5u header supported | High |  |
| 00300100 | Cleartext submission of password | High | CWE-319 |
| 00300200 | External service interaction (DNS) | Information | CWE-406,CWE-918 |
| 00300210 | External service interaction (HTTP) | High | CWE-406,CWE-918 |
| 00300220 | External service interaction (SMTP) | Information | CWE-16,CWE-406 |
| 00400100 | Referer-dependent response | Information | CWE-16,CWE-213 |
| 00400110 | Spoofable client IP address | Information | CWE-16 |
| 00400120 | User agent-dependent response | Information | CWE-16 |
| 00400200 | Password returned in later response | Medium | CWE-204 |
| 00400300 | Password submitted using GET method | Low | CWE-598 |
| 00400400 | Password returned in URL query string | Low | CWE-598 |
| 00400480 | SQL statement in request parameter | Medium | CWE-598 |
| 00400500 | Cross-domain POST | Information | CWE-16 |
| 00400600 | ASP.NET ViewState without MAC enabled | High | CWE-642 |
| 00400700 | XML entity expansion | Medium | CWE-776 |
| 00400800 | Long redirection response | Information | CWE-698 |
| 00400900 | Serialized object in HTTP message | High | CWE-502 |
| 00400a00 | Duplicate cookies set | Information | CWE-16 |
| 00400b00 | Input returned in response (stored) | Information | CWE-116,CWE-20 |
| 00400c00 | Input returned in response (reflected) | Information | CWE-116,CWE-20 |
| 00400d00 | Suspicious input transformation (reflected) | Information | CWE-20 |
| 00400e00 | Suspicious input transformation (stored) | Information | CWE-20 |
| 00400f00 | Request URL override | Information | CWE-436 |
| 00500080 | Vulnerable JavaScript dependency | Low | CWE-1104 |
| 00500100 | Open redirection (reflected) | Low | CWE-601 |
| 00500101 | Open redirection (stored) | Medium | CWE-601 |
| 00500110 | Open redirection (DOM-based) | Low | CWE-601 |
| 00500111 | Open redirection (reflected DOM-based) | Low | CWE-601 |
| 00500112 | Open redirection (stored DOM-based) | Medium | CWE-601 |
| 00500200 | TLS cookie without secure flag set | Medium | CWE-614 |
| 00500300 | Cookie scoped to parent domain | Low | CWE-16 |
| 00500400 | Cross-domain Referer leakage | Information | CWE-200 |
| 00500500 | Cross-domain script include | Information | CWE-829 |
| 00500600 | Cookie without HttpOnly flag set | Low | CWE-16 |
| 00500700 | Session token in URL | Medium | CWE-200,CWE-384,CWE-598 |
| 00500800 | Password field with autocomplete enabled | Low | CWE-200 |
| 00500900 | Password value set in cookie | Medium | CWE-287 |
| 00500980 | File upload functionality | Information | CWE-434 |
| 005009a0 | Frameable response (potential Clickjacking) | Information | CWE-1021,CWE-693 |
| 005009b0 | Browser cross-site scripting filter disabled | Information | CWE-16 |
| 00500a00 | HTTP TRACE method is enabled | Information | CWE-16 |
| 00500b00 | Cookie manipulation (DOM-based) | Low | CWE-565,CWE-829 |
| 00500b01 | Cookie manipulation (reflected DOM-based) | Low | CWE-565,CWE-829 |
| 00500b02 | Cookie manipulation (stored DOM-based) | Low | CWE-565,CWE-829 |
| 00500c00 | Ajax request header manipulation (DOM-based) | Low | CWE-116 |
| 00500c01 | Ajax request header manipulation (reflected DOM-based) | Low | CWE-116 |
| 00500c02 | Ajax request header manipulation (stored DOM-based) | Low | CWE-116 |
| 00500d00 | Denial of service (DOM-based) | Information | CWE-400 |
| 00500d01 | Denial of service (reflected DOM-based) | Information | CWE-400 |
| 00500d02 | Denial of service (stored DOM-based) | Low | CWE-400 |
| 00500e00 | HTML5 web message manipulation (DOM-based) | Information | CWE-20 |
| 00500e01 | HTML5 web message manipulation (reflected DOM-based) | Information | CWE-20 |
| 00500e02 | HTML5 web message manipulation (stored DOM-based) | Information | CWE-20 |
| 00500f00 | HTML5 storage manipulation (DOM-based) | Information | CWE-20 |
| 00500f01 | HTML5 storage manipulation (reflected DOM-based) | Information | CWE-20 |
| 00500f02 | HTML5 storage manipulation (stored DOM-based) | Information | CWE-20 |
| 00501000 | Link manipulation (DOM-based) | Low | CWE-20 |
| 00501001 | Link manipulation (reflected DOM-based) | Low | CWE-20 |
| 00501002 | Link manipulation (stored DOM-based) | Low | CWE-20 |
| 00501003 | Link manipulation (reflected) | Information | CWE-20,CWE-73 |
| 00501004 | Link manipulation (stored) | Information | CWE-20,CWE-73 |
| 00501100 | Document domain manipulation (DOM-based) | Medium | CWE-20 |
| 00501101 | Document domain manipulation (reflected DOM-based) | Medium | CWE-20 |
| 00501102 | Document domain manipulation (stored DOM-based) | Medium | CWE-20 |
| 00501200 | DOM data manipulation (DOM-based) | Information | CWE-20 |
| 00501201 | DOM data manipulation (reflected DOM-based) | Information | CWE-20 |
| 00501202 | DOM data manipulation (stored DOM-based) | Information | CWE-20 |
| 00501300 | CSS injection (reflected) | Medium | CWE-20,CWE-73 |
| 00501301 | CSS injection (stored) | Medium | CWE-20,CWE-73 |
| 00501400 | Client-side HTTP parameter pollution (reflected) | Low | CWE-20,CWE-233 |
| 00501401 | Client-side HTTP parameter pollution (stored) | Low | CWE-20,CWE-233 |
| 00501500 | Form action hijacking (reflected) | Medium | CWE-20,CWE-73 |
| 00501501 | Form action hijacking (stored) | Medium | CWE-20,CWE-73 |
| 00600080 | Database connection string disclosed | Medium | CWE-15,CWE-497 |
| 006000b0 | Source code disclosure | Low | CWE-18,CWE-200,CWE-388,CWE-540,CWE-541,CWE-615 |
| 006000d8 | Backup file | Information | CWE-530 |
| 00600100 | Directory listing | Information | CWE-538,CWE-548 |
| 00600200 | Email addresses disclosed | Information | CWE-200 |
| 00600300 | Private IP addresses disclosed | Information | CWE-200 |
| 00600400 | Social security numbers disclosed | Information | CWE-200 |
| 00600500 | Credit card numbers disclosed | Information | CWE-200,CWE-388 |
| 00600550 | Private key disclosed | Information | CWE-200,CWE-388 |
| 00600600 | Robots.txt file | Information | CWE-200 |
| 00600700 | Json Web Key Set disclosed | Information | CWE-200 |
| 00600800 | JWT private key disclosed | High | CWE-200 |
| 00600900 | OpenAPI definition found (active scan check) | Information | CWE-200 |
| 00600901 | OpenAPI definition found (passive scan check) | Information | CWE-200 |
| 00700100 | Cacheable HTTPS response | Information | CWE-524,CWE-525 |
| 00700200 | Base64-encoded data in parameter | Information | CWE-310,CWE-311 |
| 00800100 | Multiple content types specified | Information | CWE-436 |
| 00800200 | HTML does not specify charset | Information | CWE-16,CWE-436 |
| 00800300 | HTML uses unrecognized charset | Information | CWE-16,CWE-436 |
| 00800400 | Content type incorrectly stated | Low | CWE-16,CWE-436 |
| 00800500 | Content type is not specified | Information | CWE-16 |
| 01000100 | TLS certificate | Medium | CWE-295,CWE-326,CWE-327 |
| 01000200 | Unencrypted communications | Low | CWE-326 |
| 01000300 | Strict transport security not enforced | Low | CWE-523 |
| 01000400 | Mixed content | Information | CWE-16,CWE-319 |
| 01000500 | Hidden HTTP 2 | Information | CWE-912 |
| 08000000 | Extension generated issue | Information |  |
| 08008000 | Manually generated issue | Information |  |
| 09000000 | BCheck generated issue | Information |  |
| 09008000 | Bambda generated issue | Information |  |

Total: 183
