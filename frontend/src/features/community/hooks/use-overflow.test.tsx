import { render } from "@testing-library/react";
import { useRef } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useOverflow } from "./use-overflow";

const created = vi.fn();
const disconnected = vi.fn();

class FakeResizeObserver {
  constructor() {
    created();
  }
  observe() {}
  disconnect() {
    disconnected();
  }
}

function Probe({ tick }: { tick: number }) {
  const ref = useRef<HTMLDivElement>(null);
  const overflowing = useOverflow(ref);
  return (
    <div ref={ref} data-overflowing={overflowing} data-tick={tick}>
      <p>metin</p>
    </div>
  );
}

beforeEach(() => {
  created.mockReset();
  disconnected.mockReset();
  vi.stubGlobal("ResizeObserver", FakeResizeObserver);
});
afterEach(() => vi.unstubAllGlobals());

describe("useOverflow", () => {
  it("yeniden render'da gözlemciyi söküp yeniden kurmaz", () => {
    const { rerender } = render(<Probe tick={0} />);
    const initial = created.mock.calls.length;
    const initialDisconnects = disconnected.mock.calls.length;
    expect(initial).toBeGreaterThan(0);
    rerender(<Probe tick={1} />);
    rerender(<Probe tick={2} />);
    expect(created.mock.calls.length).toBe(initial);
    expect(disconnected.mock.calls.length).toBe(initialDisconnects);
  });
});
