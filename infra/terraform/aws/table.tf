# Single table for the whole aggregate.
#
#   pk = "FRANCHISE#<franchiseId>"                     partition of one franchise
#   sk = "FRANCHISE#<franchiseId>" | "BRANCH#<id>" | "PRODUCT#<branchId>#<id>"
#
# One query per franchise keeps every write and read inside a single partition,
# and the type-name global secondary index gives the API a keyed lookup for the
# "is this name already used" check instead of a scan.

resource "aws_dynamodb_table" "franchises" {
  count = var.create_table ? 1 : 0

  name         = var.table_name
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"
  table_class  = "STANDARD_INFREQUENT_ACCESS"

  attribute {
    name = "pk"
    type = "S"
  }

  attribute {
    name = "sk"
    type = "S"
  }

  attribute {
    name = "type"
    type = "S"
  }

  attribute {
    name = "name"
    type = "S"
  }

  global_secondary_index {
    name               = "entity-by-name"
    hash_key           = "type"
    range_key          = "name"
    projection_type    = "INCLUDE"
    non_key_attributes = ["pk", "sk"]
  }

  server_side_encryption {
    enabled = true
  }

  point_in_time_recovery {
    enabled = true
  }

  tags = var.tags

  lifecycle {
    prevent_destroy = false
  }
}
