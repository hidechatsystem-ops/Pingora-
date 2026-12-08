-- ============================================================================
-- PINGORA — Complete Supabase PostgreSQL Schema, RLS Policies, RPCs & Storage
-- Idempotent migration script. Run in Supabase Dashboard -> SQL Editor.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. PROFILES
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    user_code TEXT UNIQUE NOT NULL,
    display_name TEXT NOT NULL,
    avatar_url TEXT,
    bio TEXT DEFAULT 'Hey there! I am using PINGORA.',
    is_verified BOOLEAN DEFAULT FALSE,
    availability TEXT DEFAULT 'available' CHECK (availability IN ('available', 'busy', 'away', 'dnd')),
    privacy_last_seen TEXT DEFAULT 'everyone' CHECK (privacy_last_seen IN ('everyone', 'contacts', 'nobody')),
    privacy_online TEXT DEFAULT 'everyone' CHECK (privacy_online IN ('everyone', 'contacts', 'nobody')),
    privacy_photo TEXT DEFAULT 'everyone' CHECK (privacy_photo IN ('everyone', 'contacts', 'nobody')),
    privacy_status TEXT DEFAULT 'contacts' CHECK (privacy_status IN ('everyone', 'contacts', 'nobody')),
    read_receipts_enabled BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_profiles_user_code ON public.profiles(user_code);

-- 2. FRIENDSHIPS (Canonical ordering: user_a < user_b)
CREATE TABLE IF NOT EXISTS public.friendships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_a UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    user_b UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT friendships_order_check CHECK (user_a < user_b),
    CONSTRAINT friendships_unique UNIQUE (user_a, user_b)
);

CREATE INDEX IF NOT EXISTS idx_friendships_user_a ON public.friendships(user_a);
CREATE INDEX IF NOT EXISTS idx_friendships_user_b ON public.friendships(user_b);

-- 3. FRIEND REQUESTS
CREATE TABLE IF NOT EXISTS public.friend_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    receiver_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected')),
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT friend_requests_no_self CHECK (sender_id <> receiver_id),
    CONSTRAINT friend_requests_unique UNIQUE (sender_id, receiver_id)
);

CREATE INDEX IF NOT EXISTS idx_friend_requests_receiver ON public.friend_requests(receiver_id, status);

-- 4. CONVERSATIONS
CREATE TABLE IF NOT EXISTS public.conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    is_group BOOLEAN DEFAULT FALSE NOT NULL,
    last_message_preview TEXT,
    last_message_at TIMESTAMPTZ DEFAULT NOW(),
    last_message_sender_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL
);

-- 5. CONVERSATION MEMBERS
CREATE TABLE IF NOT EXISTS public.conversation_members (
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    joined_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    last_read_at TIMESTAMPTZ DEFAULT NOW(),
    muted BOOLEAN DEFAULT FALSE NOT NULL,
    PRIMARY KEY (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_conv_members_user ON public.conversation_members(user_id);

-- 6. MESSAGES
CREATE TABLE IF NOT EXISTS public.messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL DEFAULT 'text' CHECK (type IN ('text', 'image', 'video', 'document', 'voice', 'status_reply', 'system')),
    content TEXT DEFAULT '',
    media_url TEXT,
    media_name TEXT,
    media_size BIGINT DEFAULT 0 CHECK (media_size >= 0),
    audio_duration_sec INTEGER DEFAULT 0 CHECK (audio_duration_sec >= 0),
    waveform_json TEXT DEFAULT '[]',
    reply_to_id UUID REFERENCES public.messages(id) ON DELETE SET NULL,
    reply_preview TEXT,
    forwarded_from_id UUID REFERENCES public.messages(id) ON DELETE SET NULL,
    is_forwarded BOOLEAN DEFAULT FALSE NOT NULL,
    reactions_json TEXT DEFAULT '{}',
    deleted_for_everyone BOOLEAN DEFAULT FALSE NOT NULL,
    deleted_for_user_ids UUID[] DEFAULT '{}',
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    edited_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_messages_conv_created ON public.messages(conversation_id, created_at DESC);

-- 7. MESSAGE RECEIPTS
CREATE TABLE IF NOT EXISTS public.message_receipts (
    message_id UUID NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'sent' CHECK (status IN ('sent', 'delivered', 'seen')),
    delivered_at TIMESTAMPTZ,
    seen_at TIMESTAMPTZ,
    PRIMARY KEY (message_id, user_id)
);

-- 8. STATUSES (24-Hour Expiration)
CREATE TABLE IF NOT EXISTS public.statuses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL DEFAULT 'image' CHECK (type IN ('image', 'video', 'text')),
    media_url TEXT,
    text_content TEXT DEFAULT '',
    caption TEXT DEFAULT '',
    background_color TEXT DEFAULT '#6C2BD9',
    privacy TEXT DEFAULT 'contacts' CHECK (privacy IN ('everyone', 'contacts', 'nobody')),
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    expires_at TIMESTAMPTZ DEFAULT (NOW() + INTERVAL '24 hours') NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_statuses_expires ON public.statuses(expires_at DESC);
CREATE INDEX IF NOT EXISTS idx_statuses_user ON public.statuses(user_id, created_at DESC);

-- 9. STATUS VIEWS
CREATE TABLE IF NOT EXISTS public.status_views (
    status_id UUID NOT NULL REFERENCES public.statuses(id) ON DELETE CASCADE,
    viewer_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reaction_emoji TEXT,
    viewed_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    PRIMARY KEY (status_id, viewer_id)
);

-- 10. CALLS
CREATE TABLE IF NOT EXISTS public.calls (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    caller_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    callee_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    call_type TEXT NOT NULL CHECK (call_type IN ('voice', 'video')),
    status TEXT NOT NULL DEFAULT 'ringing' CHECK (status IN ('ringing', 'connected', 'ended', 'missed', 'rejected')),
    started_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    ended_at TIMESTAMPTZ,
    duration_sec INTEGER DEFAULT 0 NOT NULL CHECK (duration_sec >= 0),
    CONSTRAINT calls_no_self CHECK (caller_id <> callee_id)
);

CREATE INDEX IF NOT EXISTS idx_calls_participants ON public.calls(caller_id, callee_id, started_at DESC);

-- 11. CALL SIGNALS (WebRTC SDP / ICE Signaling)
CREATE TABLE IF NOT EXISTS public.call_signals (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    call_id UUID NOT NULL REFERENCES public.calls(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    receiver_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    signal_type TEXT NOT NULL CHECK (signal_type IN ('offer', 'answer', 'ice', 'hangup', 'reject', 'ringing')),
    payload TEXT NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT call_signals_no_self CHECK (sender_id <> receiver_id)
);

CREATE INDEX IF NOT EXISTS idx_call_signals_call ON public.call_signals(call_id, created_at ASC);

-- 12. USER BLOCKS
CREATE TABLE IF NOT EXISTS public.user_blocks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reason TEXT DEFAULT '',
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT user_blocks_no_self CHECK (blocker_id <> blocked_id),
    CONSTRAINT user_blocks_unique UNIQUE (blocker_id, blocked_id)
);

CREATE INDEX IF NOT EXISTS idx_user_blocks_blocker ON public.user_blocks(blocker_id);

-- 13. REPORTS
CREATE TABLE IF NOT EXISTS public.reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reported_user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reason TEXT NOT NULL DEFAULT 'abusive_behavior',
    details TEXT DEFAULT '',
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'reviewed', 'resolved', 'dismissed')),
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT reports_no_self CHECK (reporter_id <> reported_user_id)
);

CREATE INDEX IF NOT EXISTS idx_reports_reporter ON public.reports(reporter_id, created_at DESC);

-- 14. DEVICE TOKENS (Push Notification Tokens)
CREATE TABLE IF NOT EXISTS public.device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    token TEXT NOT NULL,
    platform TEXT NOT NULL DEFAULT 'android' CHECK (platform IN ('android', 'ios', 'web')),
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    CONSTRAINT device_tokens_user_token_unique UNIQUE (user_id, token)
);

CREATE INDEX IF NOT EXISTS idx_device_tokens_user ON public.device_tokens(user_id);

-- SUPPORTING REALTIME TABLES (Presence, Typing, Notifications)
CREATE TABLE IF NOT EXISTS public.user_presence (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    is_online BOOLEAN DEFAULT FALSE NOT NULL,
    last_seen_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL
);

CREATE TABLE IF NOT EXISTS public.typing_status (
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    is_typing BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ DEFAULT NOW() NOT NULL,
    PRIMARY KEY (conversation_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    actor_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    type TEXT NOT NULL CHECK (type IN ('message', 'friend_request', 'incoming_call', 'missed_call', 'status_reply', 'message_reaction')),
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    reference_id TEXT,
    is_read BOOLEAN DEFAULT FALSE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT NOW() NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_notifications_user ON public.notifications(user_id, created_at DESC);

-- ============================================================================
-- SECURITY HELPER FUNCTIONS
-- ============================================================================

CREATE OR REPLACE FUNCTION public.is_conversation_member(conv_id UUID, uid UUID)
RETURNS BOOLEAN AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.conversation_members
    WHERE conversation_id = conv_id AND user_id = uid
  );
$$ LANGUAGE sql SECURITY DEFINER STABLE SET search_path = public;

CREATE OR REPLACE FUNCTION public.are_friends(u1 UUID, u2 UUID)
RETURNS BOOLEAN AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.friendships
    WHERE user_a = LEAST(u1, u2) AND user_b = GREATEST(u1, u2)
  );
$$ LANGUAGE sql SECURITY DEFINER STABLE SET search_path = public;

CREATE OR REPLACE FUNCTION public.is_blocked_between(u1 UUID, u2 UUID)
RETURNS BOOLEAN AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.user_blocks
    WHERE (blocker_id = u1 AND blocked_id = u2)
       OR (blocker_id = u2 AND blocked_id = u1)
  );
$$ LANGUAGE sql SECURITY DEFINER STABLE SET search_path = public;

-- Auto-create profile & presence on signup
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER AS $$
DECLARE
  generated_code TEXT;
  desired_name TEXT;
  desired_code TEXT;
BEGIN
  desired_name := COALESCE(NULLIF(NEW.raw_user_meta_data->>'display_name', ''), split_part(NEW.email, '@', 1), 'Pingora User');
  desired_code := NULLIF(NEW.raw_user_meta_data->>'user_code', '');
  generated_code := COALESCE(desired_code, 'PNG-' || UPPER(SUBSTRING(REPLACE(NEW.id::TEXT, '-', ''), 1, 6)));

  INSERT INTO public.profiles (id, user_code, display_name)
  VALUES (NEW.id, generated_code, desired_name)
  ON CONFLICT (id) DO NOTHING;

  INSERT INTO public.user_presence (user_id, is_online, last_seen_at)
  VALUES (NEW.id, TRUE, NOW())
  ON CONFLICT (user_id) DO NOTHING;

  RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
  AFTER INSERT ON auth.users
  FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- Update conversation last message automatically
CREATE OR REPLACE FUNCTION public.on_message_inserted()
RETURNS TRIGGER AS $$
DECLARE
  preview TEXT;
BEGIN
  preview := CASE
    WHEN NEW.deleted_for_everyone THEN 'Message deleted'
    WHEN NEW.type = 'voice' THEN 'Voice message'
    WHEN NEW.type = 'image' THEN 'Photo'
    WHEN NEW.type = 'video' THEN 'Video'
    WHEN NEW.type = 'document' THEN COALESCE(NEW.media_name, 'Document')
    ELSE LEFT(NEW.content, 120)
  END;

  UPDATE public.conversations
  SET last_message_preview = preview,
      last_message_at = NEW.created_at,
      last_message_sender_id = NEW.sender_id,
      updated_at = NOW()
  WHERE id = NEW.conversation_id;

  RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

DROP TRIGGER IF EXISTS trg_on_message_inserted ON public.messages;
CREATE TRIGGER trg_on_message_inserted
  AFTER INSERT ON public.messages
  FOR EACH ROW EXECUTE FUNCTION public.on_message_inserted();

-- RPC: Create or get 1-to-1 private conversation
CREATE OR REPLACE FUNCTION public.create_direct_conversation(other_user_id UUID)
RETURNS UUID AS $$
DECLARE
  existing_conv_id UUID;
  new_conv_id UUID;
  me UUID := auth.uid();
BEGIN
  IF me IS NULL OR me = other_user_id THEN
    RAISE EXCEPTION 'Invalid target user';
  END IF;
  IF public.is_blocked_between(me, other_user_id) THEN
    RAISE EXCEPTION 'Cannot message a blocked user';
  END IF;

  SELECT cm1.conversation_id INTO existing_conv_id
  FROM public.conversation_members cm1
  JOIN public.conversation_members cm2 ON cm1.conversation_id = cm2.conversation_id
  JOIN public.conversations c ON c.id = cm1.conversation_id
  WHERE cm1.user_id = me AND cm2.user_id = other_user_id AND c.is_group = FALSE
  LIMIT 1;

  IF existing_conv_id IS NOT NULL THEN
    RETURN existing_conv_id;
  END IF;

  INSERT INTO public.conversations (is_group) VALUES (FALSE) RETURNING id INTO new_conv_id;
  INSERT INTO public.conversation_members (conversation_id, user_id) VALUES (new_conv_id, me), (new_conv_id, other_user_id);
  RETURN new_conv_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- RPC: Accept friend request atomically
CREATE OR REPLACE FUNCTION public.accept_friend_request(req_id UUID)
RETURNS VOID AS $$
DECLARE
  req RECORD;
  me UUID := auth.uid();
  my_name TEXT;
BEGIN
  SELECT * INTO req FROM public.friend_requests WHERE id = req_id AND receiver_id = me AND status = 'pending';
  IF NOT FOUND THEN
    RAISE EXCEPTION 'Friend request not found';
  END IF;

  UPDATE public.friend_requests SET status = 'accepted', updated_at = NOW() WHERE id = req_id;
  INSERT INTO public.friendships (user_a, user_b)
  VALUES (LEAST(req.sender_id, req.receiver_id), GREATEST(req.sender_id, req.receiver_id))
  ON CONFLICT (user_a, user_b) DO NOTHING;

  SELECT display_name INTO my_name FROM public.profiles WHERE id = me;
  INSERT INTO public.notifications (user_id, actor_id, type, title, body, reference_id)
  VALUES (req.sender_id, me, 'friend_request', 'Friend Request Accepted', COALESCE(my_name, 'Someone') || ' accepted your friend request', me::TEXT);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- RPC: Block user, optionally create report, and clean up friendships
CREATE OR REPLACE FUNCTION public.block_user_action(target_id UUID, block_reason TEXT DEFAULT '', should_report BOOLEAN DEFAULT FALSE)
RETURNS VOID AS $$
DECLARE
  me UUID := auth.uid();
BEGIN
  IF me IS NULL OR me = target_id THEN
    RAISE EXCEPTION 'Invalid user';
  END IF;

  INSERT INTO public.user_blocks (blocker_id, blocked_id, reason)
  VALUES (me, target_id, COALESCE(block_reason, ''))
  ON CONFLICT (blocker_id, blocked_id)
  DO UPDATE SET reason = EXCLUDED.reason;

  IF should_report THEN
    INSERT INTO public.reports (reporter_id, reported_user_id, reason, details)
    VALUES (me, target_id, COALESCE(NULLIF(block_reason, ''), 'user_reported'), COALESCE(block_reason, ''));
  END IF;

  DELETE FROM public.friendships WHERE user_a = LEAST(me, target_id) AND user_b = GREATEST(me, target_id);
  DELETE FROM public.friend_requests WHERE (sender_id = me AND receiver_id = target_id) OR (sender_id = target_id AND receiver_id = me);
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- RPC: Secure reaction toggle without opening messages.content to peer UPDATE
CREATE OR REPLACE FUNCTION public.toggle_message_reaction(msg_id UUID, emoji TEXT)
RETURNS VOID AS $$
DECLARE
  me UUID := auth.uid();
  msg RECORD;
  reactions JSONB;
  users_arr JSONB;
BEGIN
  SELECT * INTO msg FROM public.messages WHERE id = msg_id;
  IF NOT FOUND OR NOT public.is_conversation_member(msg.conversation_id, me) THEN
    RAISE EXCEPTION 'Unauthorized';
  END IF;

  reactions := COALESCE(NULLIF(msg.reactions_json, ''), '{}')::JSONB;
  users_arr := COALESCE(reactions -> emoji, '[]'::JSONB);

  IF users_arr ? me::TEXT THEN
    SELECT COALESCE(jsonb_agg(elem), '[]'::JSONB) INTO users_arr
    FROM jsonb_array_elements_text(users_arr) AS elem
    WHERE elem <> me::TEXT;
  ELSE
    users_arr := users_arr || to_jsonb(me::TEXT);
  END IF;

  IF jsonb_array_length(users_arr) = 0 THEN
    reactions := reactions - emoji;
  ELSE
    reactions := jsonb_set(reactions, ARRAY[emoji], users_arr, TRUE);
  END IF;

  UPDATE public.messages SET reactions_json = reactions::TEXT WHERE id = msg_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- RPC: Delete message for current user only
CREATE OR REPLACE FUNCTION public.delete_message_for_me(msg_id UUID)
RETURNS VOID AS $$
DECLARE
  me UUID := auth.uid();
  msg RECORD;
BEGIN
  SELECT * INTO msg FROM public.messages WHERE id = msg_id;
  IF NOT FOUND OR NOT public.is_conversation_member(msg.conversation_id, me) THEN
    RAISE EXCEPTION 'Unauthorized';
  END IF;

  UPDATE public.messages
  SET deleted_for_user_ids = array_append(deleted_for_user_ids, me)
  WHERE id = msg_id AND NOT (me = ANY(deleted_for_user_ids));
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- ============================================================================
-- ROW LEVEL SECURITY (RLS) — ENABLED ON ALL TABLES
-- ============================================================================

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friendships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_receipts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.statuses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.status_views ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.calls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_signals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.device_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_presence ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.typing_status ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- Profiles
DROP POLICY IF EXISTS "profiles_select" ON public.profiles;
CREATE POLICY "profiles_select" ON public.profiles FOR SELECT TO authenticated
  USING (id = auth.uid() OR NOT public.is_blocked_between(auth.uid(), id));
DROP POLICY IF EXISTS "profiles_insert" ON public.profiles;
CREATE POLICY "profiles_insert" ON public.profiles FOR INSERT TO authenticated
  WITH CHECK (id = auth.uid());
DROP POLICY IF EXISTS "profiles_update" ON public.profiles;
CREATE POLICY "profiles_update" ON public.profiles FOR UPDATE TO authenticated
  USING (id = auth.uid()) WITH CHECK (id = auth.uid());

-- Friendships
DROP POLICY IF EXISTS "friendships_select" ON public.friendships;
CREATE POLICY "friendships_select" ON public.friendships FOR SELECT TO authenticated
  USING (user_a = auth.uid() OR user_b = auth.uid());
DROP POLICY IF EXISTS "friendships_delete" ON public.friendships;
CREATE POLICY "friendships_delete" ON public.friendships FOR DELETE TO authenticated
  USING (user_a = auth.uid() OR user_b = auth.uid());

-- Friend Requests
DROP POLICY IF EXISTS "friend_requests_select" ON public.friend_requests;
CREATE POLICY "friend_requests_select" ON public.friend_requests FOR SELECT TO authenticated
  USING (sender_id = auth.uid() OR receiver_id = auth.uid());
DROP POLICY IF EXISTS "friend_requests_insert" ON public.friend_requests;
CREATE POLICY "friend_requests_insert" ON public.friend_requests FOR INSERT TO authenticated
  WITH CHECK (sender_id = auth.uid() AND NOT public.is_blocked_between(auth.uid(), receiver_id));
DROP POLICY IF EXISTS "friend_requests_update" ON public.friend_requests;
CREATE POLICY "friend_requests_update" ON public.friend_requests FOR UPDATE TO authenticated
  USING (receiver_id = auth.uid() OR sender_id = auth.uid())
  WITH CHECK (receiver_id = auth.uid() OR sender_id = auth.uid());
DROP POLICY IF EXISTS "friend_requests_delete" ON public.friend_requests;
CREATE POLICY "friend_requests_delete" ON public.friend_requests FOR DELETE TO authenticated
  USING (sender_id = auth.uid() OR receiver_id = auth.uid());

-- Conversations & Members
DROP POLICY IF EXISTS "conversations_select" ON public.conversations;
CREATE POLICY "conversations_select" ON public.conversations FOR SELECT TO authenticated
  USING (public.is_conversation_member(id, auth.uid()));
DROP POLICY IF EXISTS "conversations_update" ON public.conversations;
CREATE POLICY "conversations_update" ON public.conversations FOR UPDATE TO authenticated
  USING (public.is_conversation_member(id, auth.uid()))
  WITH CHECK (public.is_conversation_member(id, auth.uid()));
DROP POLICY IF EXISTS "conv_members_select" ON public.conversation_members;
CREATE POLICY "conv_members_select" ON public.conversation_members FOR SELECT TO authenticated
  USING (public.is_conversation_member(conversation_id, auth.uid()));
DROP POLICY IF EXISTS "conv_members_update" ON public.conversation_members;
CREATE POLICY "conv_members_update" ON public.conversation_members FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Messages (Only sender can UPDATE message directly e.g. delete_for_everyone)
DROP POLICY IF EXISTS "messages_select" ON public.messages;
CREATE POLICY "messages_select" ON public.messages FOR SELECT TO authenticated
  USING (public.is_conversation_member(conversation_id, auth.uid()) AND NOT (auth.uid() = ANY(deleted_for_user_ids)));
DROP POLICY IF EXISTS "messages_insert" ON public.messages;
CREATE POLICY "messages_insert" ON public.messages FOR INSERT TO authenticated
  WITH CHECK (sender_id = auth.uid() AND public.is_conversation_member(conversation_id, auth.uid()));
DROP POLICY IF EXISTS "messages_update" ON public.messages;
CREATE POLICY "messages_update" ON public.messages FOR UPDATE TO authenticated
  USING (sender_id = auth.uid() AND public.is_conversation_member(conversation_id, auth.uid()))
  WITH CHECK (sender_id = auth.uid() AND public.is_conversation_member(conversation_id, auth.uid()));

-- Message Receipts
DROP POLICY IF EXISTS "receipts_select" ON public.message_receipts;
CREATE POLICY "receipts_select" ON public.message_receipts FOR SELECT TO authenticated
  USING (EXISTS (
    SELECT 1 FROM public.messages m
    WHERE m.id = message_id AND public.is_conversation_member(m.conversation_id, auth.uid())
  ));
DROP POLICY IF EXISTS "receipts_insert" ON public.message_receipts;
CREATE POLICY "receipts_insert" ON public.message_receipts FOR INSERT TO authenticated
  WITH CHECK (
    (user_id = auth.uid() AND EXISTS (
      SELECT 1 FROM public.messages m WHERE m.id = message_id AND public.is_conversation_member(m.conversation_id, auth.uid())
    ))
    OR EXISTS (
      SELECT 1 FROM public.messages m WHERE m.id = message_id AND m.sender_id = auth.uid()
    )
  );
DROP POLICY IF EXISTS "receipts_update" ON public.message_receipts;
CREATE POLICY "receipts_update" ON public.message_receipts FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Statuses (24h expiration + privacy)
DROP POLICY IF EXISTS "statuses_select" ON public.statuses;
CREATE POLICY "statuses_select" ON public.statuses FOR SELECT TO authenticated
  USING (
    expires_at > NOW() AND (
      user_id = auth.uid() OR (
        NOT public.is_blocked_between(auth.uid(), user_id) AND (
          privacy = 'everyone' OR
          (privacy = 'contacts' AND public.are_friends(auth.uid(), user_id))
        )
      )
    )
  );
DROP POLICY IF EXISTS "statuses_insert" ON public.statuses;
CREATE POLICY "statuses_insert" ON public.statuses FOR INSERT TO authenticated
  WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS "statuses_delete" ON public.statuses;
CREATE POLICY "statuses_delete" ON public.statuses FOR DELETE TO authenticated
  USING (user_id = auth.uid());

-- Status Views
DROP POLICY IF EXISTS "status_views_select" ON public.status_views;
CREATE POLICY "status_views_select" ON public.status_views FOR SELECT TO authenticated
  USING (viewer_id = auth.uid() OR EXISTS (
    SELECT 1 FROM public.statuses s WHERE s.id = status_id AND s.user_id = auth.uid()
  ));
DROP POLICY IF EXISTS "status_views_insert" ON public.status_views;
CREATE POLICY "status_views_insert" ON public.status_views FOR INSERT TO authenticated
  WITH CHECK (viewer_id = auth.uid());
DROP POLICY IF EXISTS "status_views_update" ON public.status_views;
CREATE POLICY "status_views_update" ON public.status_views FOR UPDATE TO authenticated
  USING (viewer_id = auth.uid()) WITH CHECK (viewer_id = auth.uid());

-- Calls
DROP POLICY IF EXISTS "calls_select" ON public.calls;
CREATE POLICY "calls_select" ON public.calls FOR SELECT TO authenticated
  USING (caller_id = auth.uid() OR callee_id = auth.uid());
DROP POLICY IF EXISTS "calls_insert" ON public.calls;
CREATE POLICY "calls_insert" ON public.calls FOR INSERT TO authenticated
  WITH CHECK (caller_id = auth.uid() AND NOT public.is_blocked_between(auth.uid(), callee_id));
DROP POLICY IF EXISTS "calls_update" ON public.calls;
CREATE POLICY "calls_update" ON public.calls FOR UPDATE TO authenticated
  USING (caller_id = auth.uid() OR callee_id = auth.uid())
  WITH CHECK (caller_id = auth.uid() OR callee_id = auth.uid());

-- Call Signals
DROP POLICY IF EXISTS "signals_select" ON public.call_signals;
CREATE POLICY "signals_select" ON public.call_signals FOR SELECT TO authenticated
  USING (sender_id = auth.uid() OR receiver_id = auth.uid());
DROP POLICY IF EXISTS "signals_insert" ON public.call_signals;
CREATE POLICY "signals_insert" ON public.call_signals FOR INSERT TO authenticated
  WITH CHECK (sender_id = auth.uid() AND NOT public.is_blocked_between(auth.uid(), receiver_id));

-- User Blocks
DROP POLICY IF EXISTS "user_blocks_select" ON public.user_blocks;
CREATE POLICY "user_blocks_select" ON public.user_blocks FOR SELECT TO authenticated
  USING (blocker_id = auth.uid());
DROP POLICY IF EXISTS "user_blocks_insert" ON public.user_blocks;
CREATE POLICY "user_blocks_insert" ON public.user_blocks FOR INSERT TO authenticated
  WITH CHECK (blocker_id = auth.uid());
DROP POLICY IF EXISTS "user_blocks_delete" ON public.user_blocks;
CREATE POLICY "user_blocks_delete" ON public.user_blocks FOR DELETE TO authenticated
  USING (blocker_id = auth.uid());

-- Reports
DROP POLICY IF EXISTS "reports_select" ON public.reports;
CREATE POLICY "reports_select" ON public.reports FOR SELECT TO authenticated
  USING (reporter_id = auth.uid());
DROP POLICY IF EXISTS "reports_insert" ON public.reports;
CREATE POLICY "reports_insert" ON public.reports FOR INSERT TO authenticated
  WITH CHECK (reporter_id = auth.uid() AND reporter_id <> reported_user_id);

-- Device Tokens
DROP POLICY IF EXISTS "device_tokens_select" ON public.device_tokens;
CREATE POLICY "device_tokens_select" ON public.device_tokens FOR SELECT TO authenticated
  USING (user_id = auth.uid());
DROP POLICY IF EXISTS "device_tokens_insert" ON public.device_tokens;
CREATE POLICY "device_tokens_insert" ON public.device_tokens FOR INSERT TO authenticated
  WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS "device_tokens_update" ON public.device_tokens;
CREATE POLICY "device_tokens_update" ON public.device_tokens FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS "device_tokens_delete" ON public.device_tokens;
CREATE POLICY "device_tokens_delete" ON public.device_tokens FOR DELETE TO authenticated
  USING (user_id = auth.uid());

-- User Presence
DROP POLICY IF EXISTS "presence_select" ON public.user_presence;
CREATE POLICY "presence_select" ON public.user_presence FOR SELECT TO authenticated
  USING (user_id = auth.uid() OR NOT public.is_blocked_between(auth.uid(), user_id));
DROP POLICY IF EXISTS "presence_upsert" ON public.user_presence;
CREATE POLICY "presence_upsert" ON public.user_presence FOR INSERT TO authenticated
  WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS "presence_update" ON public.user_presence;
CREATE POLICY "presence_update" ON public.user_presence FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Typing Status
DROP POLICY IF EXISTS "typing_select" ON public.typing_status;
CREATE POLICY "typing_select" ON public.typing_status FOR SELECT TO authenticated
  USING (public.is_conversation_member(conversation_id, auth.uid()));
DROP POLICY IF EXISTS "typing_insert" ON public.typing_status;
CREATE POLICY "typing_insert" ON public.typing_status FOR INSERT TO authenticated
  WITH CHECK (user_id = auth.uid() AND public.is_conversation_member(conversation_id, auth.uid()));
DROP POLICY IF EXISTS "typing_update" ON public.typing_status;
CREATE POLICY "typing_update" ON public.typing_status FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Notifications
DROP POLICY IF EXISTS "notifications_select" ON public.notifications;
CREATE POLICY "notifications_select" ON public.notifications FOR SELECT TO authenticated
  USING (user_id = auth.uid());
DROP POLICY IF EXISTS "notifications_insert" ON public.notifications;
CREATE POLICY "notifications_insert" ON public.notifications FOR INSERT TO authenticated
  WITH CHECK (actor_id = auth.uid() AND NOT public.is_blocked_between(auth.uid(), user_id));
DROP POLICY IF EXISTS "notifications_update" ON public.notifications;
CREATE POLICY "notifications_update" ON public.notifications FOR UPDATE TO authenticated
  USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());
DROP POLICY IF EXISTS "notifications_delete" ON public.notifications;
CREATE POLICY "notifications_delete" ON public.notifications FOR DELETE TO authenticated
  USING (user_id = auth.uid());

-- ============================================================================
-- PRIVATE STORAGE BUCKETS & STRICT MEDIA ACCESS POLICIES
-- ============================================================================

INSERT INTO storage.buckets (id, name, public)
VALUES
  ('avatars', 'avatars', false),
  ('chat-media', 'chat-media', false),
  ('voice-messages', 'voice-messages', false),
  ('statuses', 'statuses', false)
ON CONFLICT (id) DO UPDATE SET public = false;

DROP POLICY IF EXISTS "storage_public_read" ON storage.objects;
DROP POLICY IF EXISTS "storage_authenticated_upload" ON storage.objects;
DROP POLICY IF EXISTS "storage_owner_delete" ON storage.objects;

-- Avatars: authenticated non-blocked read, owner-only write/delete in <user_id>/...
DROP POLICY IF EXISTS "avatars_select" ON storage.objects;
CREATE POLICY "avatars_select" ON storage.objects FOR SELECT TO authenticated
  USING (
    bucket_id = 'avatars' AND (
      (storage.foldername(name))[1] = auth.uid()::text
      OR NOT public.is_blocked_between(auth.uid(), ((storage.foldername(name))[1])::uuid)
    )
  );
DROP POLICY IF EXISTS "avatars_insert" ON storage.objects;
CREATE POLICY "avatars_insert" ON storage.objects FOR INSERT TO authenticated
  WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
DROP POLICY IF EXISTS "avatars_update" ON storage.objects;
CREATE POLICY "avatars_update" ON storage.objects FOR UPDATE TO authenticated
  USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
DROP POLICY IF EXISTS "avatars_delete" ON storage.objects;
CREATE POLICY "avatars_delete" ON storage.objects FOR DELETE TO authenticated
  USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

-- Chat Media & Voice Messages: strictly conversation-member access in <conversation_id>/...
DROP POLICY IF EXISTS "chat_media_select" ON storage.objects;
CREATE POLICY "chat_media_select" ON storage.objects FOR SELECT TO authenticated
  USING (
    bucket_id IN ('chat-media', 'voice-messages')
    AND public.is_conversation_member(((storage.foldername(name))[1])::uuid, auth.uid())
  );
DROP POLICY IF EXISTS "chat_media_insert" ON storage.objects;
CREATE POLICY "chat_media_insert" ON storage.objects FOR INSERT TO authenticated
  WITH CHECK (
    bucket_id IN ('chat-media', 'voice-messages')
    AND public.is_conversation_member(((storage.foldername(name))[1])::uuid, auth.uid())
  );
DROP POLICY IF EXISTS "chat_media_delete" ON storage.objects;
CREATE POLICY "chat_media_delete" ON storage.objects FOR DELETE TO authenticated
  USING (bucket_id IN ('chat-media', 'voice-messages') AND owner = auth.uid());

-- Statuses: owner or authorized friends/non-blocked viewers in <user_id>/...
DROP POLICY IF EXISTS "statuses_storage_select" ON storage.objects;
CREATE POLICY "statuses_storage_select" ON storage.objects FOR SELECT TO authenticated
  USING (
    bucket_id = 'statuses' AND (
      (storage.foldername(name))[1] = auth.uid()::text
      OR (
        NOT public.is_blocked_between(auth.uid(), ((storage.foldername(name))[1])::uuid)
        AND (
          public.are_friends(auth.uid(), ((storage.foldername(name))[1])::uuid)
          OR EXISTS (
            SELECT 1 FROM public.statuses s
            WHERE s.user_id = ((storage.foldername(name))[1])::uuid
              AND s.privacy = 'everyone'
              AND s.expires_at > NOW()
          )
        )
      )
    )
  );
DROP POLICY IF EXISTS "statuses_storage_insert" ON storage.objects;
CREATE POLICY "statuses_storage_insert" ON storage.objects FOR INSERT TO authenticated
  WITH CHECK (bucket_id = 'statuses' AND (storage.foldername(name))[1] = auth.uid()::text);
DROP POLICY IF EXISTS "statuses_storage_delete" ON storage.objects;
CREATE POLICY "statuses_storage_delete" ON storage.objects FOR DELETE TO authenticated
  USING (bucket_id = 'statuses' AND (storage.foldername(name))[1] = auth.uid()::text);

-- ============================================================================
-- REALTIME PUBLICATION (IDEMPOTENT)
-- ============================================================================

DO $$
DECLARE
  tbl TEXT;
  tables TEXT[] := ARRAY[
    'messages', 'message_receipts', 'typing_status', 'user_presence',
    'friend_requests', 'friendships', 'statuses', 'status_views',
    'notifications', 'calls', 'call_signals', 'profiles', 'user_blocks'
  ];
BEGIN
  FOREACH tbl IN ARRAY tables LOOP
    BEGIN
      EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I', tbl);
    EXCEPTION WHEN duplicate_object THEN
      NULL;
    END;
  END LOOP;
END $$;
