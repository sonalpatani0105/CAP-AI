const mongoose = require('mongoose');

const currentAffairsSchema = new mongoose.Schema(
  {
    providerId: {
      type: String,
      index: true,
      default: ''
    },

    title: {
      type: String,
      required: [true, 'Article title is required'],
      trim: true
    },

    titleHindi: {
      type: String,
      default: ''
    },

    summary: {
      type: String,
      required: [true, 'Article summary is required']
    },

    summaryHindi: {
      type: String,
      default: ''
    },

    content: {
      type: String,
      required: [true, 'Article full content is required']
    },

    contentHindi: {
      type: String,
      default: ''
    },

    category: {
      type: String,
      required: true,
      enum: [
        'National',
        'International',
        'Economy',
        'Polity',
        'Science & Tech',
        'Environment',
        'Defence',
        'General'
      ],
      default: 'National'
    },

    source: {
      type: String,
      default: 'The Hindu / PIB / Indian Express'
    },

    url: {
      type: String,
      default: '',
      index: true
    },

    date: {
      type: Date,
      default: Date.now,
      index: true
    },

    examRelevance: {
      type: String,
      default: 'GS Paper II & III'
    },

    keyFacts: {
      type: [String],
      default: []
    },

    tags: {
      type: [String],
      default: []
    },

    imageUrl: {
      type: String,
      default: ''
    }
  },
  {
    timestamps: true
  }
);

//currentAffairsSchema.index({ category: 1, date: -1 });
//currentAffairsSchema.index({ providerId: 1 });
//currentAffairsSchema.index({ url: 1 }, { sparse: true });
//currentAffairsSchema.index({ title: 'text', summary: 'text', content: 'text' });

currentAffairsSchema.index({ category: 1, date: -1 });
currentAffairsSchema.index({ title: 'text', summary: 'text', content: 'text' });

module.exports =
  mongoose.models.CurrentAffairs ||
  mongoose.model('CurrentAffairs', currentAffairsSchema);
