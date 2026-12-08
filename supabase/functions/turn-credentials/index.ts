// Supabase Edge Function: turn-credentials
// Issues short-lived WebRTC ICE/TURN credentials exclusively to authenticated users.
// Deploy with: supabase functions deploy turn-credentials
// Configure Edge Function secrets in Supabase Dashboard:
//   TURN_URLS            (comma-separated, e.g. "stun:stun.l.google.com:19302,turn:turn.example.com:3478?transport=udp,turns:turn.example.com:5349?transport=tcp")
//   TURN_SHARED_SECRET   (coturn use-auth-secret shared key for HMAC-SHA1 ephemeral credentials)
//   TURN_TTL_SECONDS     (optional, default 600 = 10 minutes)

import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

async function hmacSha1Base64(secret: string, message: string): Promise<string> {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret),
    { name: "HMAC", hash: "SHA-1" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, enc.encode(message));
  return btoa(String.fromCharCode(...new Uint8Array(sig)));
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Missing authorization header" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
    const supabase = createClient(supabaseUrl, supabaseAnonKey, {
      global: { headers: { Authorization: authHeader } },
    });

    const { data: { user }, error } = await supabase.auth.getUser();
    if (error || !user) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const rawUrls = (Deno.env.get("TURN_URLS") ?? "stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302")
      .split(",")
      .map((u) => u.trim())
      .filter((u) => u.length > 0);

    const stunUrls = rawUrls.filter((u) => u.startsWith("stun:"));
    const turnUrls = rawUrls.filter((u) => u.startsWith("turn:") || u.startsWith("turns:"));

    const iceServers: Array<{ urls: string[]; username?: string; credential?: string }> = [];
    if (stunUrls.length > 0) {
      iceServers.push({ urls: stunUrls });
    }

    const ttl = Number(Deno.env.get("TURN_TTL_SECONDS") ?? "600");
    const sharedSecret = Deno.env.get("TURN_SHARED_SECRET") ?? "";

    if (turnUrls.length > 0 && sharedSecret.length > 0) {
      const expiry = Math.floor(Date.now() / 1000) + ttl;
      const ephemeralUsername = `${expiry}:${user.id}`;
      const ephemeralCredential = await hmacSha1Base64(sharedSecret, ephemeralUsername);
      iceServers.push({
        urls: turnUrls,
        username: ephemeralUsername,
        credential: ephemeralCredential,
      });
    }

    return new Response(JSON.stringify({ iceServers, ttl }), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
