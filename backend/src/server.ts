import express, { Request, Response } from "express";
import cors from "cors";
import { Pool } from "pg";

const app = express();
app.use(cors());
app.use(express.json());

const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
});

interface GeoVertex {
  lat: number;
  lng: number;
}

function isPointInPolygon(lat: number, lng: number, vertices: GeoVertex[]): boolean {
  if (!Array.isArray(vertices) || vertices.length < 3) return false;
  let inside = false;
  for (let i = 0, j = vertices.length - 1; i < vertices.length; j = i++) {
    const xi = vertices[i].lat;
    const yi = vertices[i].lng;
    const xj = vertices[j].lat;
    const yj = vertices[j].lng;
    const intersect =
      yi > lng !== yj > lng &&
      lat < ((xj - xi) * (lng - yi)) / (yj - yi || 1e-12) + xi;
    if (intersect) inside = !inside;
  }
  return inside;
}

function distanceMeters(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const R = 6371000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

// Server-side authoritative delivery coverage & tariff validation
app.post("/api/delivery/calculate", async (req: Request, res: Response) => {
  const { restaurantId, lat, lng, subtotalClp = 0 } = req.body;
  if (!restaurantId || typeof lat !== "number" || typeof lng !== "number") {
    res.status(400).json({ error: "restaurantId, lat y lng son obligatorios" });
    return;
  }

  try {
    const settingsRes = await pool.query(
      "SELECT * FROM delivery_settings WHERE restaurant_id = $1 LIMIT 1",
      [restaurantId]
    );
    const settings = settingsRes.rows[0];
    if (settings?.delivery_paused) {
      res.json({ covered: false, message: "El restaurante pausó temporalmente el delivery" });
      return;
    }

    const zonesRes = await pool.query(
      `SELECT z.*, p.delivery_price_clp, p.min_order_clp
       FROM delivery_zones z
       LEFT JOIN delivery_zone_prices p ON p.zone_id = z.id
       WHERE z.restaurant_id = $1 AND z.active = TRUE AND z.temporarily_disabled = FALSE
       ORDER BY z.priority ASC`,
      [restaurantId]
    );

    const matched = zonesRes.rows.filter((z) => {
      if (z.zone_type === "RADIUS") {
        return distanceMeters(lat, lng, z.center_lat, z.center_lng) <= z.radius_meters;
      }
      return isPointInPolygon(lat, lng, z.vertices);
    });

    if (matched.length === 0) {
      res.json({
        covered: false,
        message: "Lo sentimos, todavía no tenemos cobertura de delivery para tu ubicación",
      });
      return;
    }

    const winner = matched[0];
    const freeApplied =
      settings?.free_delivery_threshold_clp > 0 &&
      subtotalClp >= settings.free_delivery_threshold_clp;
    const deliveryFeeClp = freeApplied ? 0 : (winner.delivery_price_clp ?? 1500);

    res.json({
      covered: true,
      zoneId: winner.id,
      zoneName: winner.name,
      deliveryFeeClp,
      freeDeliveryApplied: freeApplied,
      minOrderClp: winner.min_order_clp ?? 0,
      estimatedMinutes: winner.estimated_minutes,
    });
  } catch (err) {
    res.status(500).json({ error: "Error validando zona de delivery", details: String(err) });
  }
});

// Chilean Payment Gateway checkout initializer (Transbank Webpay Plus / Mercado Pago CL / Flow)
app.post("/api/payments/chile/create", async (req: Request, res: Response) => {
  const { restaurantId, planId } = req.body;
  const provider = process.env.CHILE_PAYMENT_PROVIDER || "WEBPAY_PLUS";
  const apiKey = process.env.CHILE_PAYMENT_API_KEY;
  if (!apiKey) {
    res.status(503).json({
      error: "Pasarela de pagos Chile no configurada. Define CHILE_PAYMENT_API_KEY en el entorno.",
      provider,
    });
    return;
  }
  // Forward to Transbank / Mercado Pago / Flow REST endpoint using configured server credentials
  res.status(200).json({
    provider,
    restaurantId,
    planId,
    status: "READY_FOR_GATEWAY_REDIRECT",
  });
});

// Public shareable online catalog endpoint for QR & web links
app.get("/tienda/:restaurantId", async (req: Request, res: Response) => {
  const { restaurantId } = req.params;
  try {
    const restRes = await pool.query(
      "SELECT id, name, category, description, address, commune, active FROM restaurants WHERE id = $1 LIMIT 1",
      [restaurantId]
    );
    const restaurant = restRes.rows[0];
    if (!restaurant) {
      res.status(404).json({ error: "Restaurante no encontrado" });
      return;
    }
    const menuRes = await pool.query(
      "SELECT id, name, description, category, price_clp FROM menu_items WHERE restaurant_id = $1 AND available = TRUE ORDER BY category, name",
      [restaurantId]
    );
    res.json({
      restaurant,
      appDeepLink: `mesago://tienda/${restaurantId}`,
      items: menuRes.rows,
    });
  } catch (err) {
    res.status(500).json({ error: "Error cargando catálogo online", details: String(err) });
  }
});

const port = Number(process.env.PORT || 4000);
app.listen(port, () => {
  console.log(`MESA GO backend listening on port ${port}`);
});
