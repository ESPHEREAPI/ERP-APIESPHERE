export interface Module {
  id:           number;
  code:         string;
  title:        string;
  titleKey?:    string;
  icon:         string;
  iconDisabled: string;
  enabled:      boolean;
  description?: string;
}
