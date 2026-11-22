export const authOptions = (token?: string | null) =>
  token ? { headers: { Authorization: `Bearer ${token}` } } : undefined;