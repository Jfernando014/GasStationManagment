const terms: Record<string, string> = {
  MONDAY: 'Lunes', TUESDAY: 'Martes', WEDNESDAY: 'Miércoles', THURSDAY: 'Jueves',
  FRIDAY: 'Viernes', SATURDAY: 'Sábado', SUNDAY: 'Domingo', DAY: 'Día', NIGHT: 'Noche',
  HOLIDAY: 'Festivo', REGULAR: 'Regular', AVAILABLE: 'Disponible', UNAVAILABLE: 'No disponible', PARTIAL: 'Parcial',
  LUBRICANTE: 'Lubricante', ADITIVO: 'Aditivo', REFRIGERANTE: 'Refrigerante', OTRO: 'Otro'
};

export function customerLabel(value: string): string {
  return value.replace(/\b[A-Z_]+\b/g, word => terms[word] ?? word);
}

export function customerSource(value: string): string {
  return /HU-\d+|SR-\d+|Excel|[A-ZÁÉÍÓÚ_]+![A-Z]+\d|OBJETIVOS|PONDERACION|ESCENARIOS|PARAMETROS|CALC METAS|MODELO NUEVO|PRESUPUESTO\s+\d{4}/i.test(value)
    ? 'Fuente de referencia del perfil' : value;
}

export function customerDate(value: string): string {
  const monthOnly = /^\d{4}-\d{2}$/.test(value);
  const date = new Date(monthOnly ? value + '-01T00:00:00Z' : value.length === 10 ? value + 'T00:00:00Z' : value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat('es-CO', {
    day: monthOnly ? undefined : 'numeric', month: monthOnly ? 'long' : 'short', year: 'numeric', timeZone: monthOnly || value.length === 10 ? 'UTC' : 'America/Bogota',
    ...(value.length > 10 ? { hour: '2-digit', minute: '2-digit' } as const : {})
  }).format(date);
}

export function customerDocument(value: string | null): string {
  return !value || value.startsWith('SIN-ASIGNAR') ? 'Documento no registrado' : 'C.C. ' + value;
}
