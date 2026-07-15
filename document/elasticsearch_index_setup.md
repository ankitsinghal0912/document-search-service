# Elasticsearch Index Setup and Analyzer Configuration

This document describes how the `documents` index is set up in Elasticsearch, including the custom tokenizers, filters, and analyzers used for N-gram and Edge N-gram indexing.

## 1. Index Settings and Mappings

The Elasticsearch index is structured with custom analyzers to support both prefix matching (search-as-you-type) and substring matching (partial word searches).

### Settings (`settings.json`)
The settings file defines custom tokenizers and analyzers:
- **`edge_ngram_tokenizer`**: Starts tokenizing from the beginning of words (min length = 2, max length = 15). Used for autocomplete.
- **`ngram_tokenizer`**: Tokenizes arbitrary substrings of words (min length = 3, max length = 10). Used for middle-of-word partial matches.

### Mappings (`mappings.json`)
- **`title`**: Uses `edge_ngram_analyzer` for prefix autocomplete queries, and has a sub-field `title.ngram` using `ngram_analyzer` for substring queries.
- **`content`**: Uses `ngram_analyzer` for substring queries.
- **`_routing`**: Configured to require routing by `tenantId` to ensure documents belonging to the same tenant reside on the same shard.

---

## 2. Feeding Settings and Mappings to Elasticsearch

### Method A: Automated Initialization (Spring Boot)
The Spring Boot application automatically checks if the `documents` index exists on startup. If not, it reads the settings and mappings JSON streams from the classpath and creates it.
- **Configuration Class**: `com.search.service.config.ElasticsearchIndexInitializer`
- **Location of JSON configs**: `src/main/resources/elasticsearch/`

### Method B: Manual feeding via cURL REST API
If you need to manually initialize the index, use the following cURL request:

```bash
curl -X PUT "http://localhost:9200/documents" -H 'Content-Type: application/json' -d'
{
  "settings": {
    "analysis": {
      "analyzer": {
        "ngram_analyzer": {
          "type": "custom",
          "tokenizer": "ngram_tokenizer",
          "filter": ["lowercase"]
        },
        "edge_ngram_analyzer": {
          "type": "custom",
          "tokenizer": "edge_ngram_tokenizer",
          "filter": ["lowercase"]
        }
      },
      "tokenizer": {
        "ngram_tokenizer": {
          "type": "ngram",
          "min_gram": 3,
          "max_gram": 10,
          "token_chars": ["letter", "digit"]
        },
        "edge_ngram_tokenizer": {
          "type": "edge_ngram",
          "min_gram": 2,
          "max_gram": 15,
          "token_chars": ["letter", "digit"]
        }
      }
    }
  },
  "mappings": {
    "_routing": {
      "required": true
    },
    "properties": {
      "id": { "type": "keyword" },
      "tenantId": { "type": "keyword" },
      "title": {
        "type": "text",
        "analyzer": "edge_ngram_analyzer",
        "search_analyzer": "standard",
        "fields": {
          "ngram": {
            "type": "text",
            "analyzer": "ngram_analyzer",
            "search_analyzer": "standard"
          }
        }
      },
      "content": {
        "type": "text",
        "analyzer": "ngram_analyzer",
        "search_analyzer": "standard"
      },
      "tags": { "type": "keyword" },
      "createdAt": { "type": "date" },
      "updatedAt": { "type": "date" }
    }
  }
}'
```
