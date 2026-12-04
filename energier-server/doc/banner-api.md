# Banner API

Banner images for the web client: one banner per product and one banner for the
company home page. The bytes are stored in Postgres (`energir.banner`), so the
deployment does not need a shared upload folder or an external media service.

## Data model

| Field | Type | Notes |
|---|---|---|
| `id` | integer | |
| `companyId` | integer | owning company (implicit) |
| `productId` | integer | `null` = the company home-page banner |
| `contentType` | string | `image/png`, `image/jpeg`, `image/webp` or `image/gif` |
| `fileName` | string | original file name, used in the download header |
| `size` | long | image size in bytes |
| `positionX` | double | focal point X for `object-position`, 0–100 %, default 50 |
| `positionY` | double | focal point Y for `object-position`, 0–100 %, default 50 |
| `orientation` | string | `HORIZONTAL` (full-width banner) or `VERTICAL` (left banner, summary panels right); default `HORIZONTAL` |
| `createdOn` | instant | |
| `updatedOn` | instant | changes on every replacement |

`product_id` is unique, so a product has at most one banner. The home banner is
the row with `product_id IS NULL`; uploading another one replaces it.

Limits: 5 MB per image by default (`spring.app.banner.max-size-bytes`, env
`BANNER_MAX_SIZE_BYTES`). Unsupported types return `415`, an oversized file
returns `413`.

## Endpoints

All endpoints are scoped to the authenticated user's company and require the
usual `Authorization: Bearer <token>` header.

### `GET /api/v1/banners`

Metadata for every banner of the company (no image bytes).

```json
[
  {
    "id": 7,
    "productId": null,
    "url": "/api/v1/banners/7/image",
    "contentType": "image/png",
    "fileName": "home.png",
    "size": 481233,
    "positionX": 50.0,
    "positionY": 30.0,
    "orientation": "HORIZONTAL",
    "createdOn": 1796000000.0,
    "updatedOn": 1796000000.0
  },
  {
    "id": 8,
    "productId": 3,
    "url": "/api/v1/banners/8/image",
    "contentType": "image/jpeg",
    "fileName": "product-3.jpg",
    "size": 90211,
    "positionX": 50.0,
    "positionY": 50.0,
    "orientation": "VERTICAL",
    "createdOn": 1796000100.0,
    "updatedOn": 1796000100.0
  }
]
```

### `GET /api/v1/banners/{id}`

Metadata for one banner.

### `POST /api/v1/banners` (`multipart/form-data`)

Creates or replaces a banner.

| Part | Required | Description |
|---|---|---|
| `file` | yes | the image |
| `productId` | no | product whose banner is set; omit for the home-page banner |
| `positionX` | no | focal point X percentage, 0–100 (new banners default to 50) |
| `positionY` | no | focal point Y percentage, 0–100 (new banners default to 50) |
| `orientation` | no | `HORIZONTAL` or `VERTICAL`; omitted keeps the existing value, new banners default to `HORIZONTAL` |

```bash
# Company home-page banner
curl -X POST http://localhost:8080/api/v1/banners \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@home.png"

# Product banner, vertical layout
curl -X POST http://localhost:8080/api/v1/banners \
  -H "Authorization: Bearer $TOKEN" \
  -F "productId=3" \
  -F "orientation=VERTICAL" \
  -F "file=@product-3.jpg"
```

Responds `201` with the banner metadata. Posting again for the same product (or
for the home page) replaces the image and keeps the same banner `id`.

### `PUT /api/v1/banners/{id}/position`

Adjusts the focal point used when the image is cropped into its container,
without replacing the image. Send one or both axes; omitted axes keep their
current value. Values are percentages from 0 to 100.

```bash
curl -X PUT http://localhost:8080/api/v1/banners/7/position \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"positionX": 50, "positionY": 30}'
```

Responds `200` with the updated banner metadata. Invalid values (outside
0–100) return `400`.

### `GET /api/v1/banners/{id}/image`

Returns the raw image with its `Content-Type`. The URL in `url` / `bannerUrl`
points here.

> The response is authenticated like every other endpoint, so an `<img src>`
> cannot load it directly. Fetch it with the bearer token and display the blob
> (or let the client pass the API base URL through an authorized request).

### `DELETE /api/v1/banners/{id}`

Deletes the banner. Responds `204`.

Deleting a product also deletes its banner.

## Banner URLs in other responses

`ProductResponse` and `CompanyResponse` now include `bannerUrl` plus the focal
point as `bannerPositionX` / `bannerPositionY` (percentages, or `null` when the
target has no banner). Render the image with:

```css
object-position: {bannerPositionX}% {bannerPositionY}%;
```

```json
{
  "id": 3,
  "name": "Bottled water",
  "unit": "pieces",
  "bannerUrl": "/api/v1/banners/8/image",
  "bannerPositionX": 50.0,
  "bannerPositionY": 50.0,
  "...": "…"
}
```

```json
{
  "id": 1,
  "name": "Acme",
  "code": "PE-ABC123",
  "bannerUrl": "/api/v1/banners/7/image",
  "bannerPositionX": 50.0,
  "bannerPositionY": 30.0,
  "createdOn": 1795000000.0
}
```
