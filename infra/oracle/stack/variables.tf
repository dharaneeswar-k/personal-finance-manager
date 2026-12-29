# Filled in by Oracle.
variable "tenancy_ocid" { type = string }
variable "compartment_ocid" { type = string }
variable "region" { type = string }

variable "app_name" {
  type    = string
  default = "Dharaneeswar"
  validation {
    condition     = can(regex("^[A-Za-z][A-Za-z .]{0,29}$", var.app_name))
    error_message = "Your name: letters only, up to 30."
  }
}

variable "app_username" {
  type    = string
  default = "me"
  validation {
    condition     = can(regex("^[a-z][a-z0-9]{1,29}$", var.app_username))
    error_message = "The username: small letters and digits, 2 to 30."
  }
}

variable "app_password" {
  type      = string
  sensitive = true
  validation {
    condition     = can(regex("^[A-Za-z0-9._@+=-]{12,60}$", var.app_password))
    error_message = "The password: 12 to 60 characters. Letters, digits and . _ @ + = - only."
  }
}

variable "address_name" {
  type = string
  validation {
    condition     = can(regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$", var.address_name))
    error_message = "Only the part before .duckdns.org, for example my-money."
  }
}

variable "address_token" {
  type      = string
  sensitive = true
  validation {
    condition     = can(regex("^[0-9a-fA-F-]{36}$", var.address_token))
    error_message = "Copy the whole token from the top of the DuckDNS page. It has 36 characters."
  }
}

variable "ssh_public_key" {
  type    = string
  default = ""
}
