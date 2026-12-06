import React, { useEffect, useState } from "react";
import { api } from "./api";

export function useData(path, revision = 0) {
  const [data, setData] = useState(null),
    [error, setError] = useState(""),
    [loading, setLoading] = useState(true);
  useEffect(() => {
    let active = true;
    setLoading(true);
    setError("");
    api(path)
      .then((d) => {
        if (active) setData(d);
      })
      .catch((e) => {
        if (active) setError(e.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [path, revision]);
  return { data, error, loading };
}
export function State({ error, loading }) {
  return error ? (
    <div className="alert error" role="alert">
      {error}
    </div>
  ) : loading ? (
    <div className="loading">Đang tải dữ liệu…</div>
  ) : null;
}
