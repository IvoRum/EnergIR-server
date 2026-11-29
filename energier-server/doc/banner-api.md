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

```bash
# Company home-page banner
curl -X POST http://localhost:8080/api/v1/banners \
  -H "Authorization: Bearer $TOKEN" \
  -F "file=@home.png"

# Product banner
curl -X POST http://localhost:8080/api/v1/banners \
  -H "Authorization: Bearer $TOKEN" \
  -F "productId=3" \
  -F "file=@product-3.jpg"
```

Responds `201` with the banner metadata. Posting again for the same product (or
for the home page) replaces the image and keeps the same banner `id`.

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

`ProductResponse` and `CompanyResponse` now include `bannerUrl`, a relative URL
(`/api/v1/banners/{id}/image`) or `null` when the target has no banner:

```json
{
  "id": 3,
  "name": "Bottled water",
  "unit": "pieces",
  "bannerUrl": "/api/v1/banners/8/image",
  "...": "…"
}
```

```json
{
  "id": 1,
  "name": "Acme",
  "code": "PE-ABC123",
  "bannerUrl": "/api/v1/banners/7/image",
  "createdOn": 1795000000.0
}
```
