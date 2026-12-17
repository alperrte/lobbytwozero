import { useCallback, useEffect, useRef, useState } from "react";
import type { ConversationId, UserId } from "../types/messaging.types";

/** Son sinyalden bu kadar sonra "yazıyor" silinir (gönderen 3 sn'de bir yineler). */
export const TYPING_VISIBLE_MS = 5_000;

type Typing = ReadonlyMap<ConversationId, readonly UserId[]>;

/** Canlı akıştan gelen "yazıyor" sinyalleri; kalıcı değildir, süresi dolunca kendiliğinden silinir. */
export function useTypingSignals() {
  const [typing, setTyping] = useState<Typing>(new Map());
  const timers = useRef(new Map<string, ReturnType<typeof setTimeout>>());

  const stopped = useCallback((conversationId: ConversationId, userId: UserId) => {
    const key = `${conversationId}:${userId}`;
    clearTimeout(timers.current.get(key));
    timers.current.delete(key);
    setTyping((current) => {
      const users = current.get(conversationId);
      if (!users?.includes(userId)) return current;
      const next = new Map(current);
      next.set(conversationId, users.filter((item) => item !== userId));
      return next;
    });
  }, []);

  const started = useCallback(
    (conversationId: ConversationId, userId: UserId) => {
      const key = `${conversationId}:${userId}`;
      clearTimeout(timers.current.get(key));
      timers.current.set(key, setTimeout(() => stopped(conversationId, userId), TYPING_VISIBLE_MS));
      setTyping((current) => {
        const users = current.get(conversationId) ?? [];
        return users.includes(userId) ? current : new Map(current).set(conversationId, [...users, userId]);
      });
    },
    [stopped]
  );

  useEffect(() => {
    const pending = timers.current;
    return () => pending.forEach(clearTimeout);
  }, []);

  return { typing, started, stopped };
}
