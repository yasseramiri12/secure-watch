/**
 * TypeScript mirror of the backend DTOs (package com.securewatch.securewatch.dto)
 * and enumerations (package com.securewatch.securewatch.enumeration).
 *
 * Keep this file in sync with the Java records. Dates are serialised by JSON-B
 * (Yasson) as ISO-8601 LocalDateTime strings WITHOUT offset, e.g. "2026-12-18T18:30:56.123".
 * Use `core/util/dates.ts` to parse them; never call `new Date(str)` directly.
 */

export type IsoLocalDateTime = string;

// --- Enumerations -----------------------------------------------------------
export const SEVERITES_ALERTE = ['FAIBLE', 'MOYENNE', 'ELEVEE', 'CRITIQUE'] as const;
export type SeveriteAlerte = (typeof SEVERITES_ALERTE)[number];

export const STATUTS_INCIDENT = ['OUVERT', 'EN_COURS', 'RESOLU', 'CLOTURE'] as const;
export type StatutIncident = (typeof STATUTS_INCIDENT)[number];

export const PRIORITES_INCIDENT = ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE'] as const;
export type PrioriteIncident = (typeof PRIORITES_INCIDENT)[number];

export const NIVEAUX_LOG = ['DEBOGAGE', 'INFORMATION', 'AVERTISSEMENT', 'ERREUR', 'CRITIQUE'] as const;
export type NiveauLog = (typeof NIVEAUX_LOG)[number];

// --- Auth / users -----------------------------------------------------------
export interface ConnexionRequest {
  nomUtilisateur: string;
  motDePasse: string;
}

export interface UtilisateurDto {
  id: number;
  nomUtilisateur: string;
  nom: string | null;
  prenom: string | null;
  email: string;
  actif: boolean;
  derniereConnexion: IsoLocalDateTime | null;
  roles: string[];
}

export interface ConnexionResponse {
  token: string;
  type: 'Bearer';
  expireDansSecondes: number;
  utilisateur: UtilisateurDto;
}

export interface CreerUtilisateurRequest {
  nomUtilisateur: string;
  email: string;
  nom: string;
  prenom: string;
  motDePasse: string;
  roles: string[];
}

export interface ModifierProfilRequest {
  nom: string;
  prenom: string;
  email: string;
}

export interface ChangerMotDePasseRequest {
  ancienMotDePasse: string;
  nouveauMotDePasse: string;
}

export interface RoleDto {
  id: number;
  code: string;
  libelle: string;
  description: string | null;
  roleSysteme: boolean;
  permissions: string[];
}

/** CreerRoleRequest — code must match ^[A-Z][A-Z0-9_]{2,49}$ */
export interface CreerRoleRequest {
  code: string;
  libelle: string;
  description: string | null;
}

export interface ModifierRoleRequest {
  libelle: string;
  description: string | null;
}

export interface PermissionDto {
  id: number;
  code: string;
  description: string;
  categorie: string;
}

// --- Monitoring -------------------------------------------------------------
export interface SystemeDto {
  id: number;
  nom: string;
  nomHote: string;
  adresseIP: string | null;
  typeSysteme: string;
  description: string | null;
}

export type SystemeRequest = Omit<SystemeDto, 'id'>;

export interface RegleDetectionDto {
  id: number;
  nom: string;
  description: string | null;
  critere: string;
  seuil: number;
  fenetreSecondes: number;
  niveauMinimal: NiveauLog;
  severiteAlerte: SeveriteAlerte;
  active: boolean;
  dateCreation: IsoLocalDateTime;
  dateModification: IsoLocalDateTime | null;
  creePar: string | null;
}

export interface RegleDetectionRequest {
  nom: string;
  description: string | null;
  critere: string;
  seuil: number;
  fenetreSecondes: number;
  niveauMinimal: NiveauLog;
  severiteAlerte: SeveriteAlerte;
  active: boolean;
}

export interface AlerteDto {
  id: number;
  titre: string;
  description: string | null;
  severite: SeveriteAlerte;
  dateGeneration: IsoLocalDateTime;
  systemeId: number | null;
  systemeNom: string | null;
  regleId: number | null;
  regleNom: string | null;
  nombreEvenements: number;
  identifiantsLogsGraylog: string[];
  incidentId: number | null;
}

export interface IncidentDto {
  id: number;
  reference: string;
  titre: string;
  description: string | null;
  statut: StatutIncident;
  priorite: PrioriteIncident;
  dateCreation: IsoLocalDateTime;
  dateMiseAJour: IsoLocalDateTime | null;
  dateCloture: IsoLocalDateTime | null;
  alerteId: number | null;
  assigneAId: number | null;
  assigneANomUtilisateur: string | null;
}

export interface CreerIncidentRequest {
  alerteId: number;
  priorite: PrioriteIncident;
  assigneAId: number | null;
}

export interface CommentaireDto {
  id: number;
  contenu: string;
  dateCreation: IsoLocalDateTime;
  auteurId: number;
  auteurNomUtilisateur: string;
}

export interface HistoriqueIncidentDto {
  id: number;
  action: string;
  ancienneValeur: string | null;
  nouvelleValeur: string | null;
  dateAction: IsoLocalDateTime;
  auteurId: number | null;
  auteurNomUtilisateur: string | null;
}

export interface ResultatAnalyseDto {
  logsAnalyses: number;
  reglesDeclenchees: number;
  alertesGenerees: number;
  incidentsCrees: number;
}

// --- Graylog ----------------------------------------------------------------
/** com.securewatch.securewatch.model.Log (serialised through its getters). */
export interface LogDto {
  idGraylog: string;
  horodatage: IsoLocalDateTime; // UTC
  source: string | null;
  message: string | null;
  niveau: NiveauLog | null;
  champsSupplementaires: Record<string, string>;
}

export interface GraylogMessageDto {
  idGraylog: string;
  index: string | null;
  timestamp: IsoLocalDateTime; // UTC
  source: string | null;
  message: string | null;
  sourceIp: string | null;
  username: string | null;
  facility: string | null;
  syslogLevel: number | null;
  severity: NiveauLog | null;
  additionalFields: Record<string, string>;
}

export interface GraylogSearchPage {
  messages: GraylogMessageDto[];
  totalResults: number;
  offset: number;
  limit: number;
}

// --- Errors -----------------------------------------------------------------
/** Body produced by ApiExceptionMapper. */
export interface ErreurDto {
  statut: number;
  message: string;
  horodatage: IsoLocalDateTime;
}

/** Offset pagination as used by /alertes and /incidents (debut/taille). */
export interface OffsetPage {
  debut: number;
  taille: number;
}
